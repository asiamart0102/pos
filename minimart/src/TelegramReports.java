package sg.asiaminimart.pos;

import android.content.*;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.util.concurrent.*;
import org.json.*;

// Only one bounded request at a time. Network waits never occupy the register queue.
final class TelegramReports {
    interface Api { JSONObject call(String token,String method,JSONObject body)throws Exception; }
    private final Notifications settings;
    private final SharedPreferences prefs;
    private final ExecutorService jobs;
    private final Store store;
    private final Api api;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> task;
    private volatile boolean active;

    TelegramReports(Context context,Notifications settings,ExecutorService jobs,Store store,Api api){
        prefs=context.getSharedPreferences("notifications",0);
        this.settings=settings;this.jobs=jobs;this.store=store;this.api=api;
    }
    void start(){
        if(active)return;
        active=true;
        task=worker.scheduleWithFixedDelay(this::check,1,15,TimeUnit.SECONDS);
    }
    void stop(){
        active=false;
        if(task!=null)task.cancel(true);
    }
    void close(){stop();worker.shutdownNow();}
    private void status(int bot,String message){
        prefs.edit().putString("reportStatus",Store.now()+" · Bot "+(bot+1)+" · "+message).apply();
    }
    private boolean current(String snapshot)throws JSONException{
        return active && !Thread.currentThread().isInterrupted() && settings.bots().toString().equals(snapshot);
    }
    private void check(){
        try{
            JSONArray bots=settings.bots();
            String snapshot=bots.toString();
            for(int i=0;i<bots.length() && current(snapshot);i++){
                JSONObject bot=bots.getJSONObject(i);
                if(!settings.ready(bot) || !bot.optString("chat").matches("[1-9][0-9]*"))continue;
                try{poll(bot,i,snapshot,Store.now().substring(0,10));}
                catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                catch(Exception e){status(i,"Report failed. Check connection, bot token and webhook settings.");}
            }
        }catch(JSONException ignored){}
    }
    static String command(JSONObject update,String chat,long since){
        JSONObject msg=update.optJSONObject("message");
        if(msg==null || msg.optLong("date")<since)return null;
        JSONObject dest=msg.optJSONObject("chat"),from=msg.optJSONObject("from");
        if(dest==null || from==null || !"private".equals(dest.optString("type")) ||
            !chat.equals(dest.optString("id")) || !chat.equals(from.optString("id")) || from.optBoolean("is_bot"))return null;
        String text=msg.optString("text").trim();
        return text.startsWith("/") && text.length()<=64?text:null;
    }
    private void send(JSONObject bot,String snapshot,String command,String today)throws Exception{
        if(!current(snapshot))throw new InterruptedException();
        String text=jobs.submit(()->BotReport.reply(store,command,today)).get();
        if(!current(snapshot))throw new InterruptedException();
        api.call(bot.getString("token"),"sendMessage",new JSONObject().put("chat_id",bot.getString("chat")).put("text",text));
    }
    private void poll(JSONObject bot,int i,String snapshot,String today)throws Exception{
        String token=bot.getString("token"),chat=bot.getString("chat"),id=token.split(":",2)[0];
        String closeKey="closed."+id+"."+chat;
        if(bot.optBoolean("closing") && today.compareTo(bot.getString("start"))>0 && !today.equals(prefs.getString(closeKey,""))){
            send(bot,snapshot,"/report "+BotReport.previous(today),today);
            prefs.edit().putString(closeKey,today).apply();
            status(i,"Daily summary sent");
        }
        if(!bot.optBoolean("commands") || !current(snapshot))return;
        String key="offset."+id;
        long offset=Long.parseLong(prefs.getString(key,"0"));
        JSONObject request=new JSONObject().put("offset",offset).put("limit",5).put("timeout",0)
            .put("allowed_updates",new JSONArray().put("message"));
        JSONArray updates=api.call(token,"getUpdates",request).getJSONArray("result");
        for(int j=0;j<updates.length() && current(snapshot);j++){
            JSONObject update=updates.getJSONObject(j);
            long next=update.getLong("update_id")+1;
            if(next<=offset)continue;
            String cmd=command(update,chat,bot.optLong("since"));
            if(cmd!=null){
                send(bot,snapshot,cmd,today);
                status(i,"Report sent");
            }
            prefs.edit().putString(key,String.valueOf(next)).apply();
            offset=next;
        }
    }
    static JSONObject request(String token,String method,JSONObject body)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://api.telegram.org/bot"+token+"/"+method).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(6000);
            c.setRequestMethod("POST");c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream()){
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] chunk=new byte[4096];int n;
                while((n=in.read(chunk))!=-1){
                    if(bytes.size()+n>256*1024)throw new IOException();
                    bytes.write(chunk,0,n);
                }
                JSONObject response=new JSONObject(bytes.toString("UTF-8"));
                if(!response.optBoolean("ok"))throw new IOException();
                return response;
            }
        }finally{c.disconnect();}
    }
}
