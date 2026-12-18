package sg.asiaminimart.pos;
import android.content.Context;
import org.json.*;
import java.io.File;
public class RegisterTest {
    static Store store=new Store(new Context());
    static void reject(String action,JSONObject args)throws Exception{
        try{store.run(action,args);throw new AssertionError("Unexpected success: "+action);}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args)throws Exception{
        Workbook book=new Workbook((n,g,b,p,c)->{
            long id=store.save(0,n,g,p,Store.codes(b),true);
            if(c!=null)store.setCost(id,c);
        });
        store.db.beginTransaction();
        book.read(new File(args[0]));
        store.db.setTransactionSuccessful();store.db.endTransaction();
        JSONObject p=store.product(store.owner("000011237013"));
        assert p.getLong("price")==180;
        p.put("codes","000011237013,newCode");store.run("save",p);
        book.read(new File(args[0]));
        assert store.number("SELECT count(*) FROM product")==2252;
        assert store.owner("newCode")==p.getLong("id");
        assert store.search(new JSONObject().put("q","eggs kampong")).length()>0;
        assert store.search(new JSONObject().put("q","newCode")).length()==1;
        reject("save",p.put("codes","hunts448000221000"));
        JSONObject bill=new JSONObject().put("method","Cash").put("token","x").put("tender",300).put("items",new JSONArray().put(p.put("qty",2)));
        reject("checkout",bill);
        bill.put("tender",500);
        JSONObject sale=(JSONObject)store.run("checkout",bill);
        assert sale.getLong("total")==360;
        assert !sale.getJSONArray("items").getJSONObject(0).has("costMills");
        assert store.editable(store.owner("000011237013")).getLong("costMills")==1000;
        reject("checkout",bill);
        JSONObject change=new JSONObject().put("reason","test").put("id",sale.getLong("id")).put("amount",180);
        store.run("refund",change);
        reject("refund",change.put("amount",181));reject("void",change);
        for(String method:Store.METHODS)store.run("checkout",bill.put("method",method).put("token",method));
        store.run("void",change.put("id",2));reject("void",change);reject("refund",change);
        JSONObject report=store.report(new JSONObject());
        System.out.println(report.getJSONArray("summary"));
        assert report.getJSONArray("rows").length()==6;
        assert store.report(new JSONObject().put("day","2000-01-01")).getJSONArray("rows").length()==0;
        assert store.detail("1").getLong("refunded")==180;
        JSONObject pack=(JSONObject)store.run("save",new JSONObject().put("name","Oreo 10 pack").put("price",600).put("codes","PACK10"));
        JSONObject argsSingle=new JSONObject().put("loose",true).put("name","Oreo - 1 packet").put("price",75).put("pack",pack.getLong("id"));
        JSONObject single=(JSONObject)store.run("save",argsSingle);
        reject("save",argsSingle);
        assert single.getJSONArray("codes").length()==0;
        assert store.product(pack.getLong("id")).getLong("singleId")==single.getLong("id");
        assert store.owner("PACK10")==pack.getLong("id");
        store.save(0,"Oreo 10 pack","Biscuits",600,Store.codes("PACK10"),true);
        assert store.search(new JSONObject().put("q","Oreo 10 pack").put("looseOnly",true)).length()==1;
        JSONArray oreo=store.search(new JSONObject().put("q","Oreo loose").put("looseOnly",true));
        assert oreo.length()==2;
        assert oreo.getJSONObject(0).getLong("price")==50;
        assert oreo.getJSONObject(0).getString("code").equals("7622210515278");
        assert store.search(new JSONObject().put("q","Oreo 10 pack")).length()==2;
        JSONObject mixed=(JSONObject)store.run("checkout",bill.put("method","Cash").put("token","mixed").put("tender",1000)
            .put("items",new JSONArray().put(pack.put("qty",1)).put(single.put("qty",3))));
        assert mixed.getLong("total")==825;
        String receipt=new String(Receipt.print(mixed),"US-ASCII");
        assert receipt.contains("Asia Minimart") && receipt.contains("[Loose] Oreo - 1 packet");
        assert receipt.contains("8.25") && receipt.contains("1.75");
        System.out.println(receipt.replace("\033@","").replaceAll("[\\x1b\\x1d]..",""));
        System.out.println("Register tests passed");
    }
}
