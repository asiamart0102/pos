package sg.asiaminimart.pos;

import java.util.*;
import java.math.BigDecimal;
import org.json.*;

final class Basket {
    private final List<JSONObject> lines=new ArrayList<>();
    static JSONObject obj(Object... pairs){
        JSONObject value=new JSONObject();
        try{
            for(int i=0;i<pairs.length;i+=2)value.put((String)pairs[i],pairs[i+1]);
        }catch(JSONException e){throw new IllegalArgumentException(e);}
        return value;
    }
    static long cents(String raw){
        String s=raw.trim();
        Store.check(s.matches("(?:\\d{1,6}(?:\\.\\d{0,2})?|\\.\\d{1,2})"),"Enter an amount with up to two decimal places");
        return new BigDecimal(s).movePointRight(2).longValueExact();
    }
    static boolean single(JSONObject p){return p.optInt("loose")!=0 || p.optBoolean("loose");}
    static String label(JSONObject p){return (single(p)?"Loose · ":"")+p.optString("name");}
    private static JSONObject line(JSONObject p,int qty){
        return obj("id",p.optLong("id"),"price",p.optLong("price"),"name",p.optString("name"),
            "qty",qty,"loose",single(p)?1:0);
    }
    JSONObject find(long id){
        for(JSONObject l:lines)if(l.optLong("id")==id)return l;
        return null;
    }
    void add(JSONObject p){
        JSONObject old=find(p.optLong("id"));
        int n=old==null?1:old.optInt("qty")+1;
        Store.check(n<=9999,"Maximum quantity is 9999");
        if(old!=null)lines.remove(old);
        lines.add(0,line(p,n));
    }
    void update(JSONObject p){
        JSONObject old=find(p.optLong("id"));
        if(old!=null)lines.set(lines.indexOf(old),line(p,old.optInt("qty")));
    }
    void quantity(long id,int qty){
        Store.check(qty>=0&&qty<=9999,"Enter 0 to 9999");
        JSONObject old=find(id);
        if(old==null)return;
        if(qty==0)lines.remove(old);
        else lines.set(lines.indexOf(old),line(old,qty));
    }
    void clear(){lines.clear();}
    int size(){return lines.size();}
    JSONObject get(int i){return lines.get(i);}
    long total(){
        long total=0;
        for(JSONObject p:lines)total+=p.optLong("price")*p.optInt("qty");
        return total;
    }
    JSONObject checkout(String method,long tender,String token){
        Store.check(size()>0,"Add an item first");
        Store.check(tender>=total(),"Amount received is less than the total");
        return obj("items",new JSONArray(lines),"method",method,"tender",tender,"token",token);
    }
    CustomerBill customer(String method,boolean paid,long tender){
        JSONArray publicLines=new JSONArray();
        for(JSONObject l:lines)publicLines.put(obj("name",l.optString("name"),"price",l.optLong("price"),
            "qty",l.optInt("qty"),"loose",single(l)));
        try{return new CustomerBill(obj("items",publicLines,"method",method,"paid",paid,"tender",tender));}
        catch(JSONException e){throw new IllegalStateException(e);}
    }
}
