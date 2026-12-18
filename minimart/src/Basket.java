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
        return obj("id",p.optLong("id"),"price",p.optLong("base",p.optLong("deal",p.optLong("price"))),
            "base",p.optLong("base",p.optLong("deal",p.optLong("price"))),"list",p.optLong("list",p.optLong("price")),"name",p.optString("name"),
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
        JSONObject next=line(p,n);
        if(old!=null && old.optLong("base")==next.optLong("base") && old.optLong("list")==next.optLong("list"))
            setPrice(next,old.optLong("price"));
        lines.add(0,next);
        billPrice=-1;
    }
    void update(JSONObject p){
        JSONObject old=find(p.optLong("id"));
        if(old!=null){lines.set(lines.indexOf(old),line(p,old.optInt("qty")));billPrice=-1;}
    }
    void quantity(long id,int qty){
        Store.check(qty>=0&&qty<=9999,"Enter 0 to 9999");
        JSONObject old=find(id);
        if(old==null)return;
        if(qty==0)lines.remove(old);
        else try{old.put("qty",qty);}catch(JSONException ex){throw new IllegalStateException(ex);}
        billPrice=-1;
    }
    void clear(){lines.clear();billPrice=-1;}
    private long billPrice=-1;
    static void setPrice(JSONObject item,long price){
        Store.check(price>=0 && price<=item.optLong("base"),"Check item price");
        try{item.put("price",price);}catch(JSONException e){throw new IllegalStateException(e);}
    }
    void discount(JSONObject item,long price){
        if(item==null){
            Store.check(price>=0 && price<=subtotal(),"Check bill total");
            billPrice=price==subtotal()?-1:price;
        }else{setPrice(item,price);billPrice=-1;}
    }
    static long charge(long base,String amount,String percent){
        Store.check(amount.isEmpty()!=percent.isEmpty(),"Enter either a final price or a percentage");
        if(!amount.isEmpty()){
            long price=cents(amount);
            Store.check(price<=base,"Final price exceeds the original amount");
            return price;
        }
        long rate=cents(percent);
        Store.check(rate<=10000,"Enter a percentage from 0 to 100");
        return (base*(10000-rate)+5000)/10000;
    }
    int size(){return lines.size();}
    JSONObject get(int i){return lines.get(i);}
    long total(){return billPrice<0?subtotal():billPrice;}
    long subtotal(){
        long total=0;
        for(JSONObject p:lines)total+=p.optLong("price")*p.optInt("qty");
        return total;
    }
    JSONObject checkout(String method,long tender,String token){
        Store.check(size()>0,"Add an item first");
        Store.check(tender>=total(),"Amount received is less than the total");
        return obj("items",priced(),"method",method,"tender",tender,"token",token);
    }
    // Round cumulative shares so the last line always reconciles to the exact bill.
    // Split a quantity only when its units must differ by one cent.
    private JSONArray priced(){
        if(billPrice<0)return new JSONArray(lines);
        JSONArray result=new JSONArray();
        long sum=subtotal(),running=0,previous=0;
        for(JSONObject p:lines){
            int qty=p.optInt("qty");
            running+=p.optLong("price")*qty;
            long target=(running*billPrice+sum/2)/sum;
            long share=target-previous;
            previous=target;
            int extra=(int)(share%qty);
            JSONObject part=line(p,qty-extra);
            setPrice(part,share/qty);
            result.put(part);
            if(extra>0){
                part=line(p,extra);
                setPrice(part,share/qty+1);
                result.put(part);
            }
        }
        return result;
    }
    CustomerBill customer(String method,boolean paid,long tender){
        JSONArray publicLines=new JSONArray();
        JSONArray net=priced();
        for(int i=0;i<net.length();i++){
            JSONObject l=net.optJSONObject(i);
            publicLines.put(obj("name",l.optString("name"),"price",l.optLong("price"),
            "qty",l.optInt("qty"),"loose",single(l)));
        }
        try{return new CustomerBill(obj("items",publicLines,"method",method,"paid",paid,"tender",tender));}
        catch(JSONException e){throw new IllegalStateException(e);}
    }
}
