package sg.asiaminimart.pos;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;

public class IntegrationTest {
    public static void main(String[] args)throws Exception{
        SQLiteDatabase db=new SQLiteDatabase();
        Context context=new Context(){
            public SQLiteDatabase openOrCreateDatabase(String name,int mode,Object factory){return db;}
        };
        db.execSQL("CREATE TABLE history(stamp TEXT,cashier TEXT,code TEXT,name TEXT,category TEXT,price INTEGER,qty INTEGER,total INTEGER,paid INTEGER,profit TEXT,kind TEXT,occurrence INTEGER)");
        String day=Store.now().substring(0,10);
        db.execSQL("INSERT INTO history VALUES(?, 'A','123','Old Tea','Drinks',200,2,400,350,'1.25','销售',1)",day+" 00:00:00");
        db.execSQL("INSERT INTO history VALUES(?, 'A','456','Milk','Drinks',100,1,100,100,'0.25','销售',1)",day+" 00:00:01");
        db.execSQL("INSERT INTO history VALUES(?, 'A','456','Milk','Drinks',100,-1,-100,-100,'-0.25','退货',1)",day+" 00:00:02");
        db.execSQL("CREATE TABLE sale_line(sale INTEGER,line INTEGER,product INTEGER,name TEXT,loose INTEGER,qty INTEGER,gross INTEGER,PRIMARY KEY(sale,line))");
        Store s=new Store(context);
        s=new Store(context);
        assert s.number("SELECT count(*) FROM sale")==2;
        JSONObject tea=(JSONObject)s.run("save",new JSONObject().put("name","Tea").put("price",200).put("codes","123"));
        JSONObject bill=new JSONObject().put("items",new JSONArray().put(tea.put("qty",1))).put("method","Cash").put("tender",200).put("token","test");
        assert ((JSONObject)s.run("checkout",bill)).getLong("id")==1;
        assert s.dayNet(day)==550;
        JSONObject snap=s.report(new JSONObject().put("day",day).put("handover",true));
        JSONArray groups=s.entries(snap,0,0);
        assert groups.length()==3:groups;
        assert groups.getJSONObject(0).getString("category").equals("Drinks");
        assert groups.getJSONObject(0).getLong("subtotal")==450;
        assert groups.getJSONObject(2).getString("category").equals("General");
        db.execSQL("UPDATE product SET category='New category'");
        assert s.entries(snap,0,0).toString().equals(groups.toString());
        Store.Totals t=new Store.Totals(s.report(new JSONObject().put("day",day)));
        assert t.methods[0]==200 && t.unknown==350 && t.sales-t.refunds==550;
        JSONObject item=s.grouped(day+" 00:00:00",day+" 23:59:59",10,0).getJSONObject(0);
        assert item.getLong("qty")==3 && item.getLong("amount")==550:item;
        assert BotReport.reply(s,"/report",day).contains("Net sales  5.50");
        assert new String(Receipt.print(s.detail("-1")),"US-ASCII").contains("IMPORTED SALE LINE");
        assert s.detail("-3").getBoolean("returned");
        s.run("void",new JSONObject().put("id",-2).put("reason","test"));
        s.run("refund",new JSONObject().put("id",-1).put("reason","test").put("amount",50));
        assert s.dayNet(day)==400;
        assert new History(new Store(context)).report("").getLong("net")==400;
        assert s.detail("-1").getLong("refunded")==50;
        assert s.detail("-2").has("voided");
        assert s.entries(s.report(new JSONObject().put("day",day).put("handover",true)),2,0).getJSONObject(0).getString("items").contains("Milk");
        System.out.println("Upgrade, combined totals, matching products and corrections passed");
    }
}
