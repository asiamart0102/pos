package sg.asiaminimart.pos;

import android.content.Context;
import org.json.*;
import java.util.*;

public class NotificationsTest {
    static JSONObject settings(boolean enabled,String token,String chat)throws Exception {
        JSONObject first=new JSONObject().put("index",0).put("enabled",enabled).put("token",token).put("chat",chat);
        return new JSONObject().put("bots",new JSONArray().put(first)).put("webhook",false);
    }
    public static void main(String[] args)throws Exception {
        Context ctx=new Context();
        Store store=new Store(ctx);
        List<Runnable> tasks=new ArrayList<>();
        List<JSONObject> sent=new ArrayList<>();
        Notifications notifications=new Notifications(ctx,tasks::add,(url,body)->{
            assert url.equals("https://api.telegram.org/bot123:test/sendMessage") || url.equals("https://api.telegram.org/bot456:other/sendMessage");
            sent.add(body);
            return "HTTP 200";
        });
        JSONObject item=(JSONObject)store.run("save",new JSONObject().put("name","Private item").put("price",125));
        JSONObject bill=new JSONObject().put("items",new JSONArray().put(item.put("qty",2))).put("method","Cash").put("tender",1000);
        JSONObject sale=(JSONObject)store.run("checkout",bill.put("token","initial"));
        notifications.event("checkout",sale,bill,store);
        assert tasks.isEmpty();
        for(JSONObject config:new JSONObject[]{settings(true,"","-100"),settings(true,"123:test",""),settings(true,"bad","-100")}){
            try{notifications.save(config);throw new AssertionError("Missing credentials accepted");}
            catch(IllegalArgumentException expected){}
            assert !notifications.info().getBoolean("telegram");
        }
        ctx.getSharedPreferences("notifications",0).edit().putString("token","123:test").putString("chat","-100").putBoolean("telegram",false).apply();
        notifications.event("checkout",sale,bill,store);
        assert tasks.isEmpty();
        notifications.save(settings(true,"","-100"));
        JSONObject refund=new JSONObject().put("id",sale.getLong("id")).put("amount",100).put("reason","Private reason");
        notifications.event("refund",(JSONObject)store.run("refund",refund),refund,store);
        assert tasks.isEmpty();
        for(String method:Store.METHODS){
            sale=(JSONObject)store.run("checkout",bill.put("token",method).put("method",method));
            notifications.event("checkout",sale,bill,store);
        }
        assert tasks.size()==4;
        JSONObject correction=new JSONObject().put("id",sale.getLong("id")).put("reason","error");
        notifications.event("void",(JSONObject)store.run("void",correction),correction,store);
        assert tasks.size()==4;
        for(Runnable task:tasks)task.run();
        tasks.clear();
        assert sent.size()==4;
        for(int i=0;i<sent.size();i++){
            String text=sent.get(i).getString("text");
            assert sent.get(i).getString("chat_id").equals("-100");
            assert text.contains("Sale amount  SGD 2.50") && text.contains("Payment  "+Store.METHODS.get(i));
            assert text.contains("Today's net sales  SGD "+Receipt.money(400+i*250));
            assert !text.contains("Private");
        }
        assert store.dayNet(sale.getString("stamp").substring(0,10))==900;
        assert store.dayNet("2000-01-01")==0;
        sale=(JSONObject)store.run("checkout",bill.put("token","after-void"));
        notifications.event("checkout",sale,bill,store);
        tasks.remove(0).run();
        assert sent.get(4).getString("text").contains("Today's net sales  SGD 11.50");
        System.out.println(sent.get(4).getString("text"));
        notifications.event("checkout",sale,bill,store);
        notifications.save(settings(false,"",""));
        tasks.remove(0).run();
        assert sent.size()==5;
        JSONObject both=settings(true,"123:test","-100");
        both.getJSONArray("bots").put(new JSONObject().put("token","456:other").put("enabled",true).put("chat","12345"));
        notifications.save(both);
        assert notifications.info().getInt("active")==2 && !notifications.info().toString().contains("456:other");
        notifications.event("checkout",sale,bill,store);
        tasks.remove(0).run();
        assert sent.size()==7;
        assert sent.get(5).getString("chat_id").equals("-100");
        assert sent.get(6).getString("chat_id").equals("12345");
        assert sent.get(5).getString("text").equals(sent.get(6).getString("text"));
        try{notifications.save(settings(true,"","123,456"));throw new AssertionError();}catch(IllegalArgumentException expected){}
        notifications.event("checkout",sale,bill,store);
        notifications.save(settings(true,"","678"));
        tasks.remove(0).run();
        assert sent.size()==7;
        System.out.println("Notification tests passed with fake sender");
    }
}
