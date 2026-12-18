package sg.asiaminimart.pos;

import android.content.*;
import org.json.*;
import java.util.concurrent.*;
import java.util.*;

public class ReportsTest {
    static JSONObject update(int id,long from,String command)throws Exception{
        return new JSONObject().put("update_id",id).put("message",new JSONObject()
            .put("date",System.currentTimeMillis()/1000).put("text",command)
            .put("chat",new JSONObject().put("type","private").put("id",123))
            .put("from",new JSONObject().put("id",from)));
    }
    public static void main(String[] args)throws Exception{
        Context ctx=new Context();
        Store s=new Store(ctx);
        String day=Store.now().substring(0,10);
        JSONObject p=(JSONObject)s.run("save",new JSONObject().put("name","Tea").put("price",200));
        s.setCost(p.getLong("id"),1250L);
        JSONObject bill=new JSONObject().put("tender",1000).put("items",new JSONArray().put(p.put("qty",2)));
        for(String method:Store.METHODS)s.run("checkout",bill.put("method",method).put("token",method));
        JSONObject snap=s.report(new JSONObject().put("day",day).put("handover",true)).put("Sales",true);
        assert s.entries(snap,0,0).length()==1;
        java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();
        Receipt.handover(snap,s,buffer::write);
        String paper=buffer.toString("US-ASCII");
        assert paper.contains("8 x Tea") && paper.contains("Gmart (Paywave) (1)") && !paper.contains("#1 "):paper;
        assert BotReport.reply(s,"/profit",day).contains("6.00");
        assert BotReport.reply(s,"/today",day).contains("16.00");
        assert BotReport.reply(s,"/yesterday",day).contains("Net sales  0.00");
        assert BotReport.reply(s,"/compare",day).contains(BotReport.previous(day));
        assert BotReport.reply(s,"/report 2026-02-31",day).equals(BotReport.HELP);
        assert BotReport.reply(s,"/top10",day).contains("8 × Tea");
        Notifications n=new Notifications(ctx,Runnable::run,(u,b)->"failed");
        JSONObject config=NotificationsTest.settings(true,"789:test","-55");
        JSONObject form=config.getJSONArray("bots").getJSONObject(0);
        form.put("commands",true).put("closing",true);
        try{n.save(config);throw new AssertionError();}catch(IllegalArgumentException expected){}
        form.put("chat","123");n.save(config);
        SharedPreferences prefs=ctx.getSharedPreferences("notifications",0);
        JSONArray saved=n.bots();
        saved.getJSONObject(0).put("start",BotReport.previous(day));
        prefs.edit().putString("bots",saved.toString()).apply();
        JSONArray updates=new JSONArray().put(update(4,987,"/profit")).put(update(5,123,"/report"));
        List<String> sent=new CopyOnWriteArrayList<>();
        ExecutorService jobs=Executors.newSingleThreadExecutor();
        TelegramReports worker=new TelegramReports(ctx,n,jobs,s,(token,method,body)->{
            if(method.equals("getUpdates"))return new JSONObject().put("result",updates);
            assert body.getString("chat_id").equals("123");
            sent.add(body.getString("text"));return new JSONObject();
        });
        try{
            for(int i=0;i<2;i++){
                worker.start();Thread.sleep(1800);worker.stop();
                assert sent.size()==2:sent;
                assert sent.get(0).contains(BotReport.previous(day)) && sent.get(1).contains("16.00");
                assert prefs.getString("offset.789","").equals("6");
            }
        }finally{worker.close();jobs.shutdownNow();}
        System.out.println("Grouped payments, command permissions, daily close and replay tests passed");
    }
}
