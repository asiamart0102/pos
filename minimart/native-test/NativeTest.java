package sg.asiaminimart.pos;

import android.view.*;
import android.widget.*;
import android.os.Looper;
import android.view.KeyEvent;
import java.util.*;
import org.json.*;
import static sg.asiaminimart.pos.Basket.obj;
import android.app.Dialog;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=25,manifest=Config.NONE,qualifiers="w1280dp-h720dp-land-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class NativeTest {
    Register a;
    ActivityController<Register> controller;
    @Before public void start(){
        controller=Robolectric.buildActivity(Register.class).setup();a=controller.get();
    }
    @After public void stop(){if(controller!=null)controller.pause().stop().destroy();}
    View root(){return a.panel==null?a.getWindow().getDecorView():a.panel.getWindow().getDecorView();}
    View find(View v,String s){
        if(v instanceof TextView && s.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View match=find(g.getChildAt(i),s);if(match!=null)return match;
            }
        }
        return null;
    }
    void pump()throws Exception{Thread.sleep(30);shadowOf(Looper.getMainLooper()).idleFor(200,java.util.concurrent.TimeUnit.MILLISECONDS);}
    View waitFor(String title)throws Exception{
        for(int i=0;i<60;i++){pump();View v=find(root(),title);if(v!=null)return v;}
        throw new AssertionError("Missing "+title+" / "+org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }
    void click(String title)throws Exception{
        View v=waitFor(title);
        while(!v.isClickable() && v.getParent() instanceof View)v=(View)v.getParent();
        if(v instanceof CheckBox){
            CheckBox box=(CheckBox)v;
            boolean before=box.isChecked();
            box.performClick();
            assertNotEquals(before,box.isChecked());
        }else assertTrue("Click "+title,v.performClick());
        pump();
    }
    void login()throws Exception{
        for(String digit:new String[]{"2","5","8","0"})click(digit);
        click("Unlock register");waitFor("Current bill");
    }
    void fields(View v,List<EditText> list){
        if(v instanceof EditText)list.add((EditText)v);
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)fields(group.getChildAt(i),list);
        }
    }
    EditText field(int index){
        List<EditText> list=new ArrayList<>();fields(root(),list);return list.get(index);
    }
    void scan(int... keys)throws Exception{
        for(int key:keys)a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ENTER));pump();
    }
    @Test public void handoverCategories()throws Exception{
        Store s=new Store(a);
        try{
            String date="2025-01-31";
            JSONArray items=new JSONArray();
            for(int i=1;i<=23;i++){
                items.put(obj("id",i,"name","Product "+i,"price",150,"qty",2,
                    "category",i<=21?"Drinks":i==22?"   ":"Snacks"));
            }
            s.db.execSQL("INSERT INTO sale(id,stamp,method,total,items) VALUES(1,?,'Cash',6900,?)",
                new Object[]{date+" 08:00:00",items.toString()});
            s.db.execSQL("INSERT INTO sale_line(sale,line,product,name,loose,qty,gross) VALUES(1,0,1,'Product 1',0,2,300)");
            JSONObject snap=s.report(obj("day",date,"handover",true)).put("Sales",true);
            JSONArray first=s.entries(snap,0,0),second=s.entries(snap,0,20);
            assertEquals(21,first.length());
            assertEquals("Drinks",second.getJSONObject(0).getString("category"));
            assertEquals(42,second.getJSONObject(0).getInt("units"));
            assertEquals(6300,first.getJSONObject(0).getLong("subtotal"));
            assertEquals("General",second.getJSONObject(1).getString("category"));
            assertEquals("Snacks",second.getJSONObject(2).getString("category"));
            java.io.ByteArrayOutputStream stream=new java.io.ByteArrayOutputStream();
            Receipt.handover(snap,s,stream::write);
            String paper=stream.toString("US-ASCII");
            assertEquals(1,paper.split("Drinks",-1).length-1);
            assertTrue(paper.contains("Subtotal (42 units)") && paper.contains("63.00"));
            assertTrue(paper.indexOf("General")<paper.indexOf("Snacks"));
        }finally{s.db.close();}
    }
    @Test public void handoverCutoff()throws Exception{
        Store s=new Store(a);
        try{
            String date="2024-05-10";
            s.db.execSQL("INSERT INTO sale(id,stamp,method,total,voided) VALUES "+
                "(1,'2024-05-10 00:00:00','Cash',1000,NULL),"+
                "(2,'2024-05-10 13:00:59','PayNow',450,NULL),"+
                "(3,'2024-05-10 13:01:00','Credit',800,NULL),"+
                "(4,'2024-05-10 11:00:00','Cash',250,'2024-05-10 11:15:00'),"+
                "(5,'2024-05-09 23:59:59','Gmart (Paywave)',600,NULL)");
            s.db.execSQL("INSERT INTO refund(sale,stamp,amount) VALUES (1,'2024-05-10 12:30:00',100),"+
                "(5,'2024-05-10 13:00:59',50),(2,'2024-05-10 13:01:00',150)");
            JSONObject snap=s.report(obj("day",date,"handover",true,"cut","13:00"));
            assertFalse(snap.has("rows"));
            Store.Totals t=new Store.Totals(snap);
            assertEquals(2,t.count);assertEquals(250,t.voided);assertEquals(150,t.refunds);
            assertArrayEquals(new long[]{900,450,-50,0},t.methods);
            String paper=new String(Receipt.handover(snap),"US-ASCII");
            assertTrue(paper.contains("00:00:00 - 13:00:59"));
            assertTrue(paper.matches("(?s).*NET SALES SGD +13[.]00.*"));
            assertFalse(paper.contains("\033p"));
            for(String line:paper.replaceAll("\\x1b[@]|\\x1b[aE].|\\x1d[!V].","").split("\n"))assertTrue(line,line.length()<=42);
            Store.Totals full=new Store.Totals(s.report(obj("day",date,"handover",true)));
            assertEquals(1950,full.sales-full.refunds);
            assertEquals(s.dayNet(date),full.sales-full.refunds);
        }finally{s.db.close();}
    }
    @Test public void rangeAndExpandedReport()throws Exception{
        Store s=new Store(a);
        try{
            String day="2024-02-29";
            String lines=new JSONArray().put(obj("id",3,"name","Milk","price",400,"qty",1))
                .put(obj("id",2,"name","Biscuit","price",50,"qty",3,"loose",1)).toString();
            for(int i=0;i<62;i++)s.db.execSQL("INSERT INTO sale(stamp,method,items,total) VALUES (?,?,?,?)",
                new Object[]{(i==0?"2024-02-28":i==61?"2024-03-01":day)+" 11:00:00","Cash",lines,550});
            s.db.execSQL("UPDATE sale SET voided='2024-02-29 12:00:00',reason='Wrong sale' WHERE id=2");
            s.db.execSQL("INSERT INTO refund(sale,stamp,amount,reason) VALUES (1,'2024-02-29 11:30:00',100,'Broken')");
            JSONObject args=obj("day","2024-02-01","end",day,"trends",true);
            JSONObject result=s.report(args);
            assertEquals(2,result.getJSONArray("days").length());
            assertEquals(59*550-100,result.getJSONArray("days").getJSONObject(0).getLong("net"));
            assertEquals(60,new Store.Totals(result).count);
            JSONArray products=(JSONArray)s.run("sellers",args);
            assertEquals(2,products.length());
            assertEquals(180,products.getJSONObject(0).getInt("qty"));
            JSONObject snap=s.report(obj("day",day,"handover",true));
            JSONArray grouped=s.entries(snap,0,0);
            assertEquals(2,grouped.length());
            assertEquals(177,grouped.getJSONObject(0).getInt("qty"));
            assertEquals(8850,grouped.getJSONObject(0).getInt("amount"));
            assertTrue(BotReport.reply(s,"/top10",day).contains("177 × Loose · Biscuit"));
            for(String section:Store.SECTIONS)snap.put(section,true);
            java.io.ByteArrayOutputStream stream=new java.io.ByteArrayOutputStream();
            Receipt.handover(snap,s,stream::write);
            String paper=stream.toString("US-ASCII");
            assertEquals(2,paper.split("Milk",-1).length-1);
            assertTrue(paper.contains("59 x Milk") && paper.contains("177 x [Loose] Biscuit"));
            assertTrue(paper.contains("Wrong sale") && paper.contains("Broken") && paper.contains("[Loose] Biscuit"));
            assertFalse(paper.contains("#62 ") || paper.contains("\033p"));
            assertEquals(1,paper.split("\035V",-1).length-1);
        }finally{s.db.close();}
    }
    @Test public void salesFilePreviewAndSave()throws Exception{
        String fixture=System.getenv("SALES_XLS_FIXTURE");
        Assume.assumeNotNull(fixture);
        login();click("Sales");click("Import sales (.xls)");
        android.content.Intent result=new android.content.Intent().setData(android.net.Uri.fromFile(new java.io.File(fixture)));
        a.onActivityResult(3,android.app.Activity.RESULT_OK,result);
        for(int i=0;i<1200 && a.busy;i++)pump();
        waitFor("$39,279.80");click("Save 8714 lines");
        for(int i=0;i<1200 && a.busy;i++)pump();
        waitFor("All sales history");waitFor("$39,279.80");waitFor("$1.20");
    }
    @Test public void importedHistory()throws Exception{
        login();click("Sales");waitFor("Import sales (.xls)");click("All sales history");
        waitFor("Import .xls");
        Store s=new Store(a);
        s.db.execSQL("INSERT INTO history VALUES('2026-09-12 10:00:00','Test','001','Tea','Drinks',250,2,500,500,'1','销售',1,NULL)");
        s.integrate(0);
        s.db.close();
        click("All dates");waitFor("Tea");waitFor("$5.00");
        click("2026-09  ›");waitFor("Daily net sales");click("2026-09-12  ›");waitFor("Daily sales");click("X1    10:00:00   ·   Unknown   ·   Sale");waitFor("Print line");waitFor("Refund");
    }
    @Test public void fullSale()throws Exception{
        a.getSharedPreferences("hardware",0).edit().putInt("drawer",-1).apply();
        login();click("+ Product");waitFor("Save product");
        field(0).setText("Milk");field(1).setText("1.75");field(2).setText("0.759");field(3).setText("Dairy");field(4).setText("00\n01");
        click("Save product");waitFor("1 product");click("•••");waitFor("Save product");
        assertEquals("0.759",field(2).getText().toString());
        a.closePanel();click("Milk");
        waitFor("1");click("+");waitFor("$3.50");click("−");waitFor("1");
        scan(KeyEvent.KEYCODE_0,KeyEvent.KEYCODE_1);waitFor("$3.50");
        click("Cash");waitFor("Cash payment");click("$5");waitFor("$1.50");
        click("Record Cash  ·  $3.50");waitFor("Print receipt?");click("No, next sale");
        assertEquals(0,a.till.cart.size());
        click("Sales");waitFor("Daily sales");waitFor("$3.50");
        click("Sales trends");click("Monthly");waitFor("$3.50");click("Best sellers");waitFor("1.  Milk");
        click("Gross sales ↓");waitFor("1.  Milk");click("Back to sales");
        click("Print handover");waitFor("Sales handover");waitFor("Print report");waitFor("$3.50");
        for(String label:new String[]{"Print sales (1)","Print refunds (0)","Print voids (0)"})
            assertTrue(((CheckBox)waitFor(label)).isChecked());
        click("Print sales (1)");click("View sales");waitFor("Handover · Sales");waitFor("Dairy  ·  2 units");click("Back to handover");
        click("Up to now");waitFor("Set cutoff time");assertFalse(((CheckBox)waitFor("Print sales (1)")).isChecked());
        click("Back to sales");click("Print handover");assertTrue(((CheckBox)waitFor("Print sales (1)")).isChecked());
        click("Back to sales");waitFor("Daily sales");
        a.closePanel();
        JSONObject sale=(JSONObject)a.perform("detail",obj("id",1));
        assertEquals(350,sale.getInt("total"));assertEquals(500,sale.getInt("tender"));
        scan(KeyEvent.KEYCODE_8,KeyEvent.KEYCODE_9);waitFor("Add product/search product");
        click("Milk");waitFor("Current bill");assertEquals(175,a.till.cart.total());
        scan(KeyEvent.KEYCODE_8,KeyEvent.KEYCODE_9);waitFor("$3.50");
        click("Other payments");click("PayNow");click("Record PayNow  ·  $3.50");
        waitFor("Print receipt?");click("No, next sale");click("Lock");login();
        assertEquals("PayNow",((JSONObject)a.perform("detail",obj("id",2))).getString("method"));
    }
    @Test public void looseAndLock()throws Exception{
        login();click("Loose items");click("+ Loose item");waitFor("Save only");
        field(0).setText("Oreo single");field(1).setText("0.75");click("Save and add to bill");
        waitFor("Loose · Oreo single");assertEquals(75,a.till.cart.total());
        click("Lock");login();waitFor("Loose · Oreo single");
        click("Clear");click("Remove all items");assertEquals(0,a.till.cart.size());
        field(0).setText("Oreo");click("Oreo single");assertEquals(75,a.till.cart.total());
    }
    @Test public void discounts()throws Exception{
        login();
        JSONObject p=(JSONObject)a.perform("save",obj("name","Tea","price",1000,"costMills",6250,"codes","TEA"));
        a.till.put(p);
        Basket cart=a.till.cart;
        click("Item discount");waitFor("Apply discount");
        field(0).setText("9");click("Apply discount");assertEquals(900,cart.total());
        waitFor("10% OFF · Saved $1.00");
        TextView original=(TextView)waitFor("$10.00");
        assertTrue((original.getPaintFlags()&android.graphics.Paint.STRIKE_THRU_TEXT_FLAG)!=0);
        click("Item discount");waitFor("Apply discount");
        field(1).setText("10");click("Apply discount");assertEquals(900,cart.total());
        a.till.put(p);assertEquals(1800,cart.total());
        waitFor("10% OFF · Saved $2.00");
        assertEquals("2 × $9.00",cart.customer("",false,0).lines[0].units);
        click("Bill discount");field(0).setText("17.99");click("Apply discount");
        assertEquals(1799,cart.customer("",false,0).total);
        JSONObject sale=(JSONObject)a.perform("checkout",cart.checkout("Cash",2000,"net"));
        assertEquals(1799,sale.getLong("total"));
        assertFalse(sale.toString().contains("costMills"));
        cart.clear();
        a.perform("save",obj("id",p.getLong("id"),"name","Tea","price",1000,"deal",850,"codes","TEA"));
        cart.add((JSONObject)a.perform("scan",obj("code","TEA")));
        assertEquals(850,cart.total());
    }
    @Test public void refundAndVoid()throws Exception{
        login();
        JSONObject p=(JSONObject)a.perform("save",obj("name","Eggs","price",250,"codes","EGG"));
        JSONObject bill=obj("items",new JSONArray().put(p.put("qty",1)),"method","Credit","token","abc");
        a.perform("checkout",bill);
        click("Sales");click("$2.50   ›");waitFor("Reprint");
        click("Refund");waitFor("Confirm refund");
        field(0).setText("0.50");field(1).setText("test");click("Confirm refund");
        waitFor("Refunded");click("Back to sales");waitFor("$2.00");
        a.closePanel();
        a.perform("checkout",bill.put("token","def"));
        click("Sales");click("$2.50   ›");click("Void sale");
        field(0).setText("test");click("Confirm void");waitFor("Back to sales");
        click("Back to sales");waitFor("$2.00");
    }
    @Test public void importAndReopen()throws Exception{
        login();
        java.io.File file=new java.io.File("../商品资料.xlsx");
        assertTrue(file.isFile());
        a.onActivityResult(1,android.app.Activity.RESULT_OK,new android.content.Intent().setData(android.net.Uri.fromFile(file)));
        for(int i=0;i<400&&a.busy;i++)pump();
        waitFor("2252 new · 0 updates");click("Confirm import");
        for(int i=0;i<400&&a.busy;i++)pump();
        waitFor("2252 products");
        controller.pause().stop().destroy();start();login();waitFor("2252 products");
        assertEquals(180,((JSONObject)a.perform("scan",obj("code","000011237013"))).getInt("price"));
        JSONObject eggs=(JSONObject)a.perform("scan",obj("code","000011237013"));
        assertFalse(eggs.has("costMills"));
        assertEquals(1000,((JSONObject)a.perform("product",eggs)).getLong("costMills"));
        field(0).setText("Oreo");waitFor("Oreo Mini Choc Loose");
    }
    @Test public void costsOnly()throws Exception{
        login();
        JSONObject old=(JSONObject)a.perform("save",obj("name","My eggs","category","Custom","price",575,"codes","000011237013,SECOND"));
        a.onActivityResult(1,android.app.Activity.RESULT_OK,new android.content.Intent().setData(android.net.Uri.fromFile(new java.io.File("../商品资料.xlsx").getCanonicalFile())));
        for(int i=0;i<400&&a.busy;i++)pump();
        click("Update costs only · 1");
        for(int i=0;i<400&&a.busy;i++)pump();
        waitFor("1 product");
        JSONObject product=(JSONObject)a.perform("product",old);
        assertEquals(1000,product.getInt("costMills"));assertEquals(575,product.getInt("price"));
        assertEquals("My eggs",product.getString("name"));assertEquals(2,product.getJSONArray("codes").length());
    }
    @Test public void cashier()throws Exception{
        login();click("Settings");waitFor("Register settings");click("Telegram settings");
        waitFor("Save preferences");click("Save preferences");waitFor("Test screen");
        a.closePanel();click("Sales");waitFor("Daily sales");click("Today");waitFor("Daily sales");
    }
    @Test public void rearScreen()throws Exception{
        int id=org.robolectric.shadows.ShadowDisplayManager.addDisplay("w1024dp-h600dp-land-mdpi");
        pump();login();
        String status=a.customer.check(true);
        assertTrue(status,status.startsWith("Connected"));
        assertTrue(a.customer.reconnect().startsWith("Connected"));
        assertTrue(a.customer.diagnostics().contains("#"+id+" "));
        org.robolectric.shadows.ShadowDisplayManager.removeDisplay(id);
        pump();
        assertEquals("No second screen detected",a.customer.check(false));
    }
    @Test public void packToSingle()throws Exception{
        a.perform("save",obj("name","Oreo box","category","Biscuits","price",550,"codes","0012"));
        login();click("•••");click("+ Create loose item from this pack");
        waitFor("Save only");field(0).setText("Oreo packet");field(1).setText("0.70");click("Save only");
        click("Loose items");click("Oreo packet");
        scan(KeyEvent.KEYCODE_0,KeyEvent.KEYCODE_0,KeyEvent.KEYCODE_1,KeyEvent.KEYCODE_2);
        waitFor("$6.20");assertEquals(2,a.till.cart.size());
        click("Other payments");click("Gmart (Paywave)");click("Record Gmart (Paywave)  ·  $6.20");
        waitFor("Print receipt?");click("No, next sale");click("Sales");click("$6.20   ›");
        waitFor("Reprint");waitFor("1 × Loose · Oreo packet");
    }
    @Test public void independentTelegramAndWebhook()throws Exception{
        login();click("Settings");click("Telegram settings");
        assertNull(find(root(),"Webhook HTTPS URL"));
        click("Enable Telegram bot 1");field(0).setText("123:dummy");field(1).setText("12345");
        click("Save preferences");waitFor("Register settings");
        android.content.SharedPreferences prefs=a.getSharedPreferences("notifications",0);
        assertFalse(prefs.getBoolean("webhook",false));
        String bots=prefs.getString("bots","");
        assertTrue(bots.contains("12345"));
        click("Webhook settings");click("Send sale, refund and void summaries to webhook");
        click("Save webhook");waitFor("Webhook HTTPS URL");
        assertFalse(prefs.getBoolean("webhook",false));
        field(0).setText("https://example.org/test");click("Save webhook");waitFor("Register settings");
        assertEquals(bots,prefs.getString("bots",""));
        assertTrue(prefs.getBoolean("webhook",false));
        click("Telegram settings");field(1).setText("56789");click("Save preferences");waitFor("Register settings");
        assertTrue(prefs.getString("bots","").contains("56789"));
        assertEquals("https://example.org/test",prefs.getString("url",""));
        prefs.edit().putString("url","").apply();
        click("Telegram settings");field(1).setText("67890");click("Save preferences");waitFor("Register settings");
        assertTrue(prefs.getString("bots","").contains("67890"));
        click("Webhook settings");click("Send sale, refund and void summaries to webhook");
        click("Save webhook");waitFor("Register settings");
        assertFalse(prefs.getBoolean("webhook",true));
    }
    @Test public void multipleBots()throws Exception{
        login();click("Settings");click("Telegram settings");
        click("Enable Telegram bot 1");field(0).setText("123:fake");field(1).setText("-1000");
        click("+ Add Telegram bot");click("Enable Telegram bot 2");
        field(2).setText("456:dummy");field(3).setText("12345");click("Save preferences");
        click("Telegram settings");waitFor("Enable Telegram bot 2");
        assertEquals("12345",field(3).getText().toString());
        assertEquals("",field(2).getText().toString());
        click("Remove");click("Save preferences");click("Telegram settings");
        assertEquals("12345",field(1).getText().toString());
        click("Enable Telegram bot 1");click("Save preferences");waitFor("Register settings");
    }
}
