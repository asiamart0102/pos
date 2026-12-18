package sg.asiaminimart.pos;

import android.content.*;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.util.concurrent.*;
import java.util.*;
import org.json.*;

final class Notifications {
    private final SharedPreferences prefs;
    interface Sender { String post(String url,JSONObject body); }
    private final Executor pool;
    private final Sender sender;
    Notifications(Context c){
        this(c,new ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,new ArrayBlockingQueue<Runnable>(128)),Notifications::post);
    }
    Notifications(Context c,Executor pool,Sender sender){
        prefs=c.getSharedPreferences("notifications",0);
        this.pool=pool;
        this.sender=sender;
    }
    // v2.0 used a single token and chat. Read those values until the first settings save.
    JSONArray bots()throws JSONException {
        String saved=prefs.getString("bots","");
        if(!saved.isEmpty())return new JSONArray(saved);
        return new JSONArray().put(new JSONObject().put("token",prefs.getString("token",""))
          .put("chat",prefs.getString("chat","")).put("enabled",prefs.getBoolean("telegram",false)));
    }
    boolean ready(JSONObject bot){
        return bot.optBoolean("enabled") && bot.optString("token").matches("[0-9]+:[A-Za-z0-9_-]+")
            && bot.optString("chat").matches("-?[1-9][0-9]*|@[A-Za-z0-9_]+");
    }
    JSONObject info() throws JSONException {
        String host="";
        if(prefs.getBoolean("webhook",false)){
            try{host=Webhook.host(prefs.getString("url",""));}
            catch(IllegalArgumentException e){host="Blocked destination";}
        }
        JSONArray saved=bots(),visible=new JSONArray();
        int active=0;
        for(int i=0;i<saved.length();i++){
            JSONObject bot=saved.getJSONObject(i);
            if(ready(bot))active++;
            visible.put(new JSONObject().put("index",i).put("enabled",ready(bot)).put("chat",bot.optString("chat"))
                .put("commands",bot.optBoolean("commands")).put("closing",bot.optBoolean("closing"))
                .put("configured",!bot.optString("token").isEmpty()));
        }
        return new JSONObject().put("telegram",active>0).put("active",active).put("bots",visible)
          .put("host",host).put("webhook",prefs.getBoolean("webhook",false))
          .put("status",prefs.getString("status","No notifications sent")+"\n"+prefs.getString("reportStatus",""));
    }
    void saveWebhook(JSONObject a) throws Exception {
        boolean web=a.getBoolean("webhook");
        String url=web?a.optString("url").trim():"";
        if(url.isEmpty() && (!web || prefs.getBoolean("webhook",false)))url=prefs.getString("url","");
        if(web){
            Store.check(!url.isEmpty(),"Enter an HTTPS URL to enable the webhook");
            Webhook.host(url);
        }
        prefs.edit().putString("url",url).putBoolean("webhook",web).apply();
    }
    void save(JSONObject a) throws Exception {
        JSONArray old=bots(),next=new JSONArray(),forms=a.getJSONArray("bots");
        Set<String> ids=new HashSet<>();
        for(int i=0;i<forms.length();i++){
            JSONObject f=forms.getJSONObject(i);
            String token=f.optString("token").trim(),chat=f.optString("chat").trim();
            boolean enabled=f.getBoolean("enabled");
            JSONObject previous=old.optJSONObject(f.optInt("index",-1));
            if(token.isEmpty()&&previous!=null)token=previous.optString("token");
            if(!enabled && token.isEmpty() && chat.isEmpty())continue;
            JSONObject bot=new JSONObject().put("token",token).put("chat",chat).put("enabled",enabled);
            boolean commands=f.optBoolean("commands"),closing=f.optBoolean("closing");
            if(enabled){
                String label="Telegram bot "+(i+1)+" · ";
                Store.check(token.matches("[0-9]+:[A-Za-z0-9_-]+"),label+"Check the bot token from BotFather");
                Store.check(chat.matches("-?[1-9][0-9]*|@[A-Za-z0-9_]+"),label+"Enter one numeric chat ID or @channel");
                if(commands||closing)Store.check(chat.matches("[1-9][0-9]*"),label+"Reports require a private numeric Telegram chat ID");
            }
            bot.put("commands",commands).put("closing",closing);
            boolean same=previous!=null && token.equals(previous.optString("token")) && chat.equals(previous.optString("chat")) && previous.optBoolean("enabled");
            if(commands)bot.put("since",same && previous.optBoolean("commands")?previous.optLong("since"):System.currentTimeMillis()/1000);
            if(closing)bot.put("start",same && previous.optBoolean("closing")?previous.optString("start"):Store.now().substring(0,10));
            if(!token.isEmpty())Store.check(ids.add(token.split(":",2)[0]),"Use each bot only once");
            next.put(bot);
        }
        prefs.edit().putString("bots",next.toString())
            .putString("token","").putString("chat","").putBoolean("telegram",false).apply();
    }
    void event(String op,JSONObject sale,JSONObject args,Store store) throws JSONException {
        JSONArray list=bots();
        boolean web=prefs.getBoolean("webhook",false),any=false;
        if(op.equals("checkout"))for(int i=0;i<list.length();i++)any|=ready(list.getJSONObject(i));
        boolean tg=any;
        if(!tg && !web)return;
        String url=prefs.getString("url",""),snapshot=list.toString();
        // Capture the net on the serialized register queue immediately after commit.
        // Later sales, or midnight during delivery, must not change this message.
        String text=tg?"Asia Minimart\nSale #"+sale.getLong("id")+"  ·  "+sale.getString("stamp")+
            "\nSale amount  SGD "+Receipt.money(sale.getLong("total"))+
            "\nPayment  "+sale.getString("method")+
            "\nToday's net sales  SGD "+Receipt.money(store.dayNet(sale.getString("stamp").substring(0,10))):null;
        JSONObject summary=new JSONObject().put("event",op).put("sale",sale.getLong("id")).put("time",Store.now())
          .put("method",sale.getString("method")).put("currency","SGD")
          .put("amountCents",op.equals("refund")?args.getLong("amount"):sale.getLong("total"));
        Runnable send=()->{
            String status="";
            if(web && prefs.getBoolean("webhook",false) && url.equals(prefs.getString("url",""))){
                try{
                    Webhook.host(url);
                    status+="Webhook "+sender.post(url,summary);
                }catch(IllegalArgumentException e){status+="Webhook blocked";}
            }
            if(tg){
                for(int i=0;i<list.length();i++){
                    JSONObject bot=list.optJSONObject(i);
                    if(!ready(bot))continue;
                    try{
                        if(!snapshot.equals(bots().toString()))break;
                        JSONObject message=new JSONObject().put("chat_id",bot.getString("chat")).put("text",text);
                        status+=" Bot "+(i+1)+" "+sender.post("https://api.telegram.org/bot"+bot.getString("token")+"/sendMessage",message);
                    }catch(Exception e){status+=" Bot "+(i+1)+" failed";}
                }
            }
            if(!status.isEmpty())prefs.edit().putString("status",Store.now()+" "+status).apply();
        };
        try{pool.execute(send);}
        catch(RejectedExecutionException e){
            prefs.edit().putString("status",Store.now()+" Delivery queue full. Notification skipped.").apply();
        }
    }
    private static String post(String url,JSONObject payload){
        HttpsURLConnection connection=null;
        try{
            connection=(HttpsURLConnection)new URL(url).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(4000);connection.setReadTimeout(4000);
            connection.setRequestMethod("POST");connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=connection.getOutputStream()){out.write(payload.toString().getBytes("UTF-8"));}
            return "HTTP "+connection.getResponseCode();
        }catch(Exception e){return "failed";}
        finally{if(connection!=null)connection.disconnect();}
    }
}
