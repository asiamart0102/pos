package sg.asiaminimart.pos;

import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import static sg.asiaminimart.pos.Basket.obj;

final class SettingsPage extends Ui {
    SettingsPage(Register a){super(a);}
    private String gb(long size){return String.format(Locale.US,"%.2f GB",size/1073741824.0);}
    void open(){a.action("settings",obj(),result->show((JSONObject)result));}
    private void show(JSONObject s)throws Exception{
        LinearLayout b=panel("Register settings",760);
        add(b,hint(s.getString("model")),2);
        LinearLayout space=block(b);
        long available=s.getLong("available");
        metric(space,"Used",gb(s.getLong("total")-available));
        metric(space,"Available",gb(available));
        metric(space,"SQLite",String.format(Locale.US,"%.2f MB",s.getLong("database")/1048576.0));
        LinearLayout screen=add(b,row(),16);
        LinearLayout desc=flex(screen,column(),1,0);
        add(desc,text("Customer display",17,INK,true),0);
        TextView status=add(desc,hint(a.customer.check(false)),5);
        TextView info=add(b,hint(a.customer.diagnostics()),6);
        Runnable refresh=()->info.setText(a.customer.diagnostics());
        add(screen,btn("Test screen",()->{
            status.setText(a.customer.check(true));info.postDelayed(refresh,1500);
        }),6);
        add(screen,btn("Reconnect",()->{
            status.setText(a.customer.reconnect());info.postDelayed(refresh,1500);
        }),6);
        add(b,hint("Check the rear display for a 10-second countdown. If another app covers it, close that app and tap Reconnect."),5);
        List<String> keys=new ArrayList<>(Arrays.asList("imin","lan","serial"));
        List<String> labels=new ArrayList<>(Arrays.asList("iMin D4 · built-in USB","LAN · 192.168.43.22:9100","Serial · /dev/ttySerialPrinter · 9600"));
        List<String> devices=new ArrayList<>();
        list(b,s.getJSONArray("usb"),Integer.MAX_VALUE,d->{
            String label=d.optString("name")+" "+d.optString("id");
            devices.add(label);
            if(d.optBoolean("print")){keys.add(d.optString("id"));labels.add("USB · "+label);}
        });
        String route=s.getString("printer");
        if(!keys.contains(route)){keys.add(route);labels.add("Disconnected USB · "+route);}
        Spinner printer=choices(b,"Receipt printer · 80 mm, one copy",labels,keys.indexOf(route));
        Spinner drawer=choices(b,"Drawer · opens on cash sales",Arrays.asList("Printer pin 2","Printer pin 5","iMin D4 drawer","Disabled"),
            s.getInt("drawer")<0?3:s.getInt("drawer"));
        LinearLayout buttons=add(b,row(),12);
        flex(buttons,primary("Save hardware",()->{
            int pos=drawer.getSelectedItemPosition();
            a.action("setup",obj("printer",keys.get(printer.getSelectedItemPosition()),"drawer",pos==3?-1:pos),value->{
                toast("Hardware settings saved");open();
            });
        }),1,0);
        flex(buttons,btn("Test print",()->test("test","Receipt sent")),1,6);
        flex(buttons,btn("Open drawer",()->test("drawer","Drawer signal sent")),1,6);
        add(b,hint("Save changes before testing. Only select LAN if the IP belongs to your printer."),8);
        add(b,hint("USB devices · "+(devices.isEmpty()?"None":android.text.TextUtils.join(", ",devices))),12);
        JSONArray keyboards=s.getJSONArray("inputs");
        List<String> inputs=new ArrayList<>();
        for(int i=0;i<keyboards.length();i++)inputs.add(keyboards.optString(i));
        add(b,hint("Keyboard inputs · "+(inputs.isEmpty()?"None":android.text.TextUtils.join(", ",inputs))),8);
        EditText scan=field(b,"Scanner test · tap and scan without recording a sale","",TEXT);
        TextView suffix=add(b,hint("Waiting for Enter or Tab"),4);
        scan.setOnKeyListener((view,key,event)->{
            if(key!=KeyEvent.KEYCODE_TAB && key!=KeyEvent.KEYCODE_ENTER && key!=KeyEvent.KEYCODE_NUMPAD_ENTER)return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                suffix.setText("Received "+val(scan)+(key==KeyEvent.KEYCODE_TAB?" + Tab":" + Enter"));scan.selectAll();
            }
            return true;
        });
        JSONObject net=s.getJSONObject("notifications");
        add(b,hint("Telegram · "+(net.optBoolean("telegram")?net.optInt("active")+" active":"Off")+"     Webhook · "+
            (net.optBoolean("webhook")?net.optString("host"):"Off")+"     LAN printing · "+(route.equals("lan")?"192.168.43.22":"Off")),16);
        LinearLayout actions=add(b,row(),12);
        flex(actions,btn("Export local SQLite backup",()->a.choose(true)),1,0);
        flex(actions,btn("Telegram settings",()->notifications(net)),1,8);
        flex(actions,btn("Webhook settings",()->webhook(net)),1,8);
    }
    private void test(String op,String message){a.action(op,obj(),r->toast(message));}
    private CheckBox toggle(LinearLayout b,String label,boolean enabled){
        CheckBox check=new CheckBox(a);
        check.setText(label);check.setTextColor(INK);check.setChecked(enabled);check.setMinHeight(dp(46));
        return add(b,check,10);
    }
    private final class BotForm {
        final LinearLayout card;
        final CheckBox enabled,commands,closing;
        final EditText token,chat;
        final int index;
        BotForm(LinearLayout container,List<BotForm> forms,JSONObject bot){
            index=bot.optInt("index",-1);
            card=add(container,pad(column(),12,10),10);
            card.setBackground(box(BG,LINE,12));
            LinearLayout heading=add(card,row(),0);
            enabled=new CheckBox(a);enabled.setTextColor(INK);
            enabled.setChecked(bot.optBoolean("enabled"));flex(heading,enabled,1,0);
            add(heading,danger("Remove",()->{
                container.removeView(card);forms.remove(this);renumber(forms);
            }),5);
            token=field(card,"Bot token","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
            if(bot.optBoolean("configured"))token.setHint("Saved · leave blank to keep");
            chat=field(card,"Chat ID",bot.optString("chat"),TEXT);
            chat.setHint("One chat ID or @channel");
            commands=toggle(card,"Allow report commands including profit",bot.optBoolean("commands"));
            closing=toggle(card,"Send daily closing summary",bot.optBoolean("closing"));
            add(card,hint("Reports require a private chat ID. Use a dedicated bot for commands. Send /help for the list. The register must be open and online. Yesterday’s close sends on the first active check after midnight."),6);
            forms.add(this);renumber(forms);
        }
        JSONObject config(){
            return obj("index",index,"enabled",enabled.isChecked(),"token",val(token),"chat",val(chat),
                "commands",commands.isChecked(),"closing",closing.isChecked());
        }
    }
    private void renumber(List<BotForm> forms){
        for(int i=0;i<forms.size();i++)forms.get(i).enabled.setText("Enable Telegram bot "+(i+1));
    }
    private void notifications(JSONObject net){
        LinearLayout b=panel("Telegram settings",690);
        add(b,hint("Each enabled bot sends every completed sale to one chat. Includes sale number, date, time, amount, payment method and today’s net sales. Costs are private."),6);
        LinearLayout container=add(b,column(),0);
        List<BotForm> forms=new ArrayList<>();
        list(container,net.optJSONArray("bots"),Integer.MAX_VALUE,bot->new BotForm(container,forms,bot));
        if(forms.isEmpty())new BotForm(container,forms,obj());
        add(b,btn("+ Add Telegram bot",()->new BotForm(container,forms,obj())),10);
        add(b,hint("Telegram only needs a bot token and chat ID. Webhook settings are separate."),12);
        add(b,primary("Save preferences",()->{
            JSONArray bots=new JSONArray();
            for(BotForm form:forms)bots.put(form.config());
            a.action("notify",obj("bots",bots),r->{toast("Telegram settings saved");open();});
        }),16);
        add(b,hint(net.optString("status")),12);
    }
    private void webhook(JSONObject net){
        LinearLayout b=panel("Webhook settings",620);
        add(b,hint("Optional. Leave off if you only use Telegram."),6);
        CheckBox web=toggle(b,"Send sale, refund and void summaries to webhook",net.optBoolean("webhook"));
        LinearLayout destination=add(b,column(),4);
        EditText url=field(destination,"Webhook HTTPS URL","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        url.setHint("https://");
        if(net.optBoolean("webhook"))add(destination,hint("Current destination · "+net.optString("host")+" · Leave blank to keep it."),6);
        destination.setVisibility(web.isChecked()?View.VISIBLE:View.GONE);
        web.setOnCheckedChangeListener((v,on)->destination.setVisibility(on?View.VISIBLE:View.GONE));
        add(b,primary("Save webhook",()->a.action("saveWebhook",obj("webhook",web.isChecked(),"url",val(url)),
            r->{toast("Webhook settings saved");open();})),16);
        add(b,hint(net.optString("status")),12);
    }
}
