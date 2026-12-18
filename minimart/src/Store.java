package sg.asiaminimart.pos;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.Context;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;

final class Store {
    final SQLiteDatabase db;
    static final List<String> METHODS = Arrays.asList("Cash","PayNow","Gmart (Paywave)","Credit");
    // Existing catalogue rows such as "Oreo Mini Choc Loose" keep their original IDs and codes.
    static final String SINGLE="(l.product IS NOT NULL OR lower(trim(p.name)) LIKE '% loose')";
    Store(Context context) {
        db=context.openOrCreateDatabase("register.db",0,null);
        db.disableWriteAheadLogging();
        db.setForeignKeyConstraintsEnabled(true);
        db.execSQL("CREATE TABLE IF NOT EXISTS product(id INTEGER PRIMARY KEY,name TEXT NOT NULL,category TEXT NOT NULL,price INTEGER NOT NULL CHECK(price>=0))");
        db.execSQL("CREATE TABLE IF NOT EXISTS product_deal(product INTEGER PRIMARY KEY REFERENCES product(id),price INTEGER NOT NULL CHECK(price>=0))");
        // Keep wholesale cost out of customer-facing queries and sale snapshots.
        db.execSQL("CREATE TABLE IF NOT EXISTS product_cost(product INTEGER PRIMARY KEY REFERENCES product(id),mills INTEGER NOT NULL CHECK(mills>=0))");
        db.execSQL("CREATE TABLE IF NOT EXISTS barcode(code TEXT PRIMARY KEY,product INTEGER NOT NULL REFERENCES product(id))");
        db.execSQL("CREATE INDEX IF NOT EXISTS aliases ON barcode(product)");
        db.execSQL("CREATE TABLE IF NOT EXISTS loose(product INTEGER PRIMARY KEY REFERENCES product(id),pack INTEGER UNIQUE REFERENCES product(id))");
        db.execSQL("CREATE TABLE IF NOT EXISTS sale(id INTEGER PRIMARY KEY,token TEXT UNIQUE,stamp TEXT,method TEXT,total INTEGER,tender INTEGER,items TEXT,voided TEXT,reason TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS dates ON sale(stamp)");
        db.execSQL("CREATE TABLE IF NOT EXISTS sale_line(sale INTEGER REFERENCES sale(id),line INTEGER,product INTEGER,name TEXT,loose INTEGER,qty INTEGER,gross INTEGER,PRIMARY KEY(sale,line))");
        db.execSQL("CREATE TABLE IF NOT EXISTS refund(id INTEGER PRIMARY KEY,sale INTEGER REFERENCES sale(id),stamp TEXT,amount INTEGER,reason TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS refundDates ON refund(stamp)");
        db.execSQL("CREATE INDEX IF NOT EXISTS refundedSale ON refund(sale)");
        db.execSQL("CREATE TABLE IF NOT EXISTS history(stamp TEXT,cashier TEXT,code TEXT,name TEXT,category TEXT,"+
            "price INTEGER,qty INTEGER,total INTEGER,paid INTEGER,profit TEXT,kind TEXT,occurrence INTEGER,"+
            "UNIQUE(stamp,cashier,code,name,category,price,qty,total,paid,profit,kind,occurrence))");
        // Permanent negative references keep Excel lines distinct from positive receipt numbers.
        db.beginTransaction();
        try{
            boolean hasCategory=false;
            try(Cursor c=db.rawQuery("PRAGMA table_info(sale_line)",new String[0])){
                while(c.moveToNext())if("category".equals(c.getString(1)))hasCategory=true;
            }
            if(!hasCategory)db.execSQL("ALTER TABLE sale_line ADD COLUMN category TEXT");
            boolean upgraded=false;
            try(Cursor c=db.rawQuery("PRAGMA table_info(history)",new String[0])){
                while(c.moveToNext())if("ref".equals(c.getString(1)))upgraded=true;
            }
            if(!upgraded){
                db.execSQL("ALTER TABLE history ADD COLUMN ref INTEGER");
                db.execSQL("CREATE UNIQUE INDEX historyRef ON history(ref)");
                integrate(0);
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    void integrate(long after){
        long base=number("SELECT coalesce(min(ref),0) FROM history");
        db.execSQL("UPDATE history SET ref=?-(rowid-?) WHERE rowid>? AND ref IS NULL",new Object[]{base,after,after});
        db.execSQL("INSERT INTO sale(id,stamp,method,total,tender) SELECT ref,stamp,'Unknown',paid,paid FROM history WHERE rowid>? AND qty>0",new Object[]{after});
    }
    static String reference(long id){return id<0?"X"+(-id):"#"+id;}
    static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new Date());
    }
    static void check(boolean ok,String message) {
        if(!ok) throw new IllegalArgumentException(message);
    }
    JSONArray query(String sql,String... args) throws JSONException {
        JSONArray rows=new JSONArray();
        try(Cursor c=db.rawQuery(sql,args)) {
            String[] names=c.getColumnNames();
            while(c.moveToNext()){
                JSONObject o=new JSONObject();
                for(int i=0;i<names.length;i++){
                    if(c.getType(i)==Cursor.FIELD_TYPE_INTEGER) o.put(names[i],c.getLong(i));
                    else o.put(names[i],c.getString(i));
                }
                rows.put(o);
            }
        }
        return rows;
    }
    long number(String sql,String... args){
        try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst()?c.getLong(0):0;}
    }
    long owner(String code){return number("SELECT product FROM barcode WHERE code=?",code);}
    void setCost(long id,Long mills){
        if(mills==null)db.execSQL("DELETE FROM product_cost WHERE product=?",new Object[]{id});
        else{
            check(mills>=0 && mills<=999999999,"Check cost price");
            db.execSQL("INSERT OR REPLACE INTO product_cost(product,mills) VALUES(?,?)",new Object[]{id,mills});
        }
    }
    JSONObject editable(long id)throws JSONException{
        JSONObject p=product(id);
        try(Cursor c=db.rawQuery("SELECT mills FROM product_cost WHERE product=?",new String[]{""+id})){
            if(c.moveToFirst())p.put("costMills",c.getLong(0));
        }
        return p;
    }
    JSONObject product(long id) throws JSONException {
        JSONObject p=query("SELECT p.*,(SELECT d.price FROM product_deal d WHERE d.product=p.id AND d.price<p.price) deal,"+SINGLE+" loose,l.pack,(SELECT product FROM loose WHERE pack=p.id) singleId FROM product p LEFT JOIN loose l ON l.product=p.id WHERE p.id=?",String.valueOf(id)).getJSONObject(0);
        JSONArray codes=new JSONArray();
        try(Cursor c=db.rawQuery("SELECT code FROM barcode WHERE product=? ORDER BY rowid",new String[]{""+id})){
            while(c.moveToNext()) codes.put(c.getString(0));
        }
        return p.put("codes",codes);
    }
    JSONArray search(JSONObject a) throws JSONException {
        String text=a.optString("q").trim(), cat=a.optString("category");
        StringBuilder where=new StringBuilder(" WHERE 1=1");
        List<String> args=new ArrayList<>();
        if(a.optBoolean("looseOnly"))where.append(" AND "+SINGLE);
        if(!cat.isEmpty()){where.append(" AND p.category=?");args.add(cat);}
        if(!text.isEmpty()) for(String term:text.split("\\s+",8)){
            where.append(" AND (instr(lower(p.name||' '||p.category||CASE WHEN l.product IS NULL THEN '' ELSE ' loose single '||coalesce(parent.name,'') END),lower(?))>0 OR EXISTS(SELECT 1 FROM barcode WHERE product=p.id AND instr(lower(code),lower(?))>0))");
            args.add(term);args.add(term);
        }
        args.add(""+owner(text));args.add(""+Math.max(0,a.optInt("offset")));
        return query("SELECT p.*,(SELECT d.price FROM product_deal d WHERE d.product=p.id AND d.price<p.price) deal,"+SINGLE+" loose,(SELECT code FROM barcode WHERE product=p.id ORDER BY rowid LIMIT 1) code FROM product p LEFT JOIN loose l ON l.product=p.id LEFT JOIN product parent ON parent.id=l.pack"+
            where+" ORDER BY (p.id=?) DESC,coalesce(l.pack,p.id),p.id LIMIT 49 OFFSET ?",args.toArray(new String[0]));
    }
    long save(long id,String name,String category,long price,Collection<String> codes,boolean merge){
        name=name.trim();category=category.trim();
        check(!name.isEmpty() && name.length()<=200,"Enter a product name (up to 200 characters)");
        check(price>=0 && price<=99999999,"Check the price");
        if(category.isEmpty()) category="General";
        for(String code:codes){
            check(code.length()<=128 && !code.isEmpty(),"Check barcode length");
            long match=owner(code);
            if(merge && id==0) id=match;
            check(match==0 || match==id,"Barcode already belongs to another product: "+code);
        }
        if(id==0){
            db.execSQL("INSERT INTO product(name,category,price) VALUES(?,?,?)",new Object[]{name,category,price});
            id=number("SELECT last_insert_rowid()");
        }else{
            db.execSQL("UPDATE product SET name=?,category=?,price=? WHERE id=?",new Object[]{name,category,price,id});
            if(!merge) db.execSQL("DELETE FROM barcode WHERE product=?",new Object[]{id});
        }
        for(String code:codes) db.execSQL("INSERT OR IGNORE INTO barcode VALUES(?,?)",new Object[]{code,id});
        return id;
    }
    static Set<String> codes(String s){
        Set<String> out=new LinkedHashSet<>();
        for(String c:s.split("[\\n,;，；|]")) if(!c.trim().isEmpty()) out.add(c.trim());
        return out;
    }
    static final String DETAIL="SELECT s.*,coalesce((SELECT sum(amount) FROM refund WHERE sale=s.id),0) refunded FROM sale s WHERE id=?";
    JSONObject detail(String id) throws JSONException {
        if(Long.parseLong(id)<0){
            JSONObject line=query("SELECT stamp,cashier,code,name,category,price,qty,paid FROM history WHERE ref=?",id).getJSONObject(0);
            boolean returned=line.getLong("qty")<0;
            JSONObject o=returned?new JSONObject().put("id",Long.parseLong(id)).put("stamp",line.getString("stamp"))
                .put("total",line.getLong("paid")).put("tender",0).put("method","Unknown").put("refunded",0):query(DETAIL,id).getJSONObject(0);
            return o.put("imported",true).put("returned",returned).put("items",new JSONArray().put(line))
                .put("refunds",query("SELECT * FROM refund WHERE sale=?",id));
        }
        JSONObject o=query(DETAIL,id).getJSONObject(0);
        return o.put("items",new JSONArray(o.getString("items"))).put("refunds",query("SELECT * FROM refund WHERE sale=?",id));
    }
    JSONObject checkout(JSONObject a) throws JSONException {
        String method=a.getString("method"),token=a.getString("token");
        check(METHODS.contains(method) && !token.isEmpty(),"Choose payment method");
        check(number("SELECT count(*) FROM sale WHERE token=?",token)==0,"Sale already recorded. Check Sales.");
        JSONArray cart=a.getJSONArray("items"),items=new JSONArray();
        long total=0;
        for(int i=0;i<cart.length();i++){
            JSONObject line=cart.getJSONObject(i);
            JSONObject p=query("SELECT p.*,(SELECT d.price FROM product_deal d WHERE d.product=p.id AND d.price<p.price) deal,"+SINGLE+" loose FROM product p LEFT JOIN loose l ON l.product=p.id WHERE p.id=?",line.getString("id")).getJSONObject(0);
            int qty=line.getInt("qty");
            check(qty>0 && qty<=9999,"Quantity must be 1 to 9999");
            long charged=line.getLong("price"),base=p.optLong("deal",p.getLong("price"));
            check(p.getLong("price")==line.optLong("list",charged) && base==line.optLong("base",charged),"Price changed. Remove and add the product again.");
            check(charged>=0 && charged<=base,"Invalid discounted price");
            p.remove("deal");
            p.put("price",charged);
            total+=charged*qty;
            items.put(p.put("qty",qty));
        }
        check(items.length()>0 && total<=99999999,"Check bill total");
        long tender=method.equals("Cash")?a.getLong("tender"):total;
        check(tender>=total && tender<=99999999,"Check amount received");
        db.execSQL("INSERT INTO sale(id,token,stamp,method,total,tender,items) VALUES((SELECT coalesce(max(id),0)+1 FROM sale WHERE id>0),?,?,?,?,?,?)",
            new Object[]{token,now(),method,total,tender,items.toString()});
        long saleId=number("SELECT last_insert_rowid()");
        indexItems(saleId,items);
        return detail(""+saleId);
    }
    private void indexItems(long saleId,JSONArray items)throws JSONException{
        for(int i=0;i<items.length();i++){
            JSONObject item=items.getJSONObject(i);
            long qty=item.getLong("qty");
            String category=item.optString("category","").trim();
            db.execSQL("INSERT OR REPLACE INTO sale_line(sale,line,product,name,loose,qty,gross,category) VALUES(?,?,?,?,?,?,?,?)",new Object[]{
                saleId,i,item.getLong("id"),item.getString("name"),item.optInt("loose"),qty,qty*item.getLong("price"),category.isEmpty()?"General":category});
        }
    }
    // Older versions stored only invoice JSON. Index the selected period once, in small batches.
    void indexRange(String lo,String hi)throws JSONException{
        long after=0;
        while(true){
            JSONArray batch=query("SELECT id,stamp,items FROM sale s INDEXED BY dates WHERE stamp BETWEEN ? AND ? AND (stamp>? OR id>?) AND voided IS NULL "+
                "AND items IS NOT NULL AND NOT EXISTS(SELECT 1 FROM sale_line WHERE sale=s.id AND line=0 AND category IS NOT NULL) ORDER BY stamp,id LIMIT 32",lo,hi,lo,""+after);
            if(batch.length()==0)return;
            db.beginTransaction();
            try{
                for(int i=0;i<batch.length();i++){
                    JSONObject row=batch.getJSONObject(i);
                    after=row.getLong("id");lo=row.getString("stamp");indexItems(after,new JSONArray(row.getString("items")));
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            if(batch.length()<32)return;
        }
    }
    static final String LINES=" FROM sale s JOIN sale_line l ON l.sale=s.id ";
    static final String RANGE=" WHERE s.stamp BETWEEN ? AND ? AND s.voided IS NULL ";
    // Match current barcode aliases without guessing from product names.
    static final String PRODUCT_ROWS="SELECT l.product product,l.name name,l.loose loose,l.qty qty,l.gross gross,l.category category"+LINES+RANGE+
        "UNION ALL SELECT coalesce(b.product,CASE WHEN h.code='' THEN 'n:'||h.name ELSE 'b:'||h.code END),"+
        "coalesce(p.name,h.name),CASE WHEN "+SINGLE+" THEN 1 ELSE 0 END,h.qty,h.paid,coalesce(nullif(trim(h.category),''),'General') "+
        "FROM history h JOIN sale s ON s.id=h.ref LEFT JOIN barcode b ON b.code=h.code "+
        "LEFT JOIN product p ON p.id=b.product LEFT JOIN loose l ON l.product=p.id "+RANGE;
    static final String GROUPED="SELECT min(name) name,loose,sum(qty) qty,sum(gross) amount FROM ("+PRODUCT_ROWS+
        ") GROUP BY product,loose ORDER BY ";
    static final String BY_UNITS="qty DESC,amount DESC,name COLLATE NOCASE,product,loose";
    JSONArray grouped(String lo,String hi,int limit,int offset)throws JSONException{
        return ranked(lo,hi,limit,offset,false);
    }
    JSONArray ranked(String lo,String hi,int limit,int offset,boolean revenue)throws JSONException{
        if(offset==0)indexRange(lo,hi);
        return query(GROUPED+(revenue?"amount DESC,qty DESC,name COLLATE NOCASE,product,loose":BY_UNITS)+
            " LIMIT ? OFFSET ?",lo,hi,lo,hi,""+limit,""+offset);
    }
    // Keep the category recorded on the invoice, even if a product is later edited.
    static final String HANDOVER_ITEMS="WITH items AS (SELECT min(name) name,loose,sum(qty) qty,sum(gross) amount,category,product FROM ("+
        PRODUCT_ROWS+") GROUP BY category,product,loose), "+
        "totals AS (SELECT category,sum(qty) units,sum(amount) subtotal FROM items GROUP BY category) "+
        "SELECT i.name,i.loose,i.qty,i.amount,i.category,t.units,t.subtotal FROM items i JOIN totals t ON t.category=i.category "+
        "ORDER BY i.category COLLATE NOCASE,i.category,i.qty DESC,i.amount DESC,i.name COLLATE NOCASE,i.product,i.loose";
    Cursor handoverProducts(JSONObject snapshot)throws JSONException{
        String day=snapshot.getString("day"),lo=day+" 00:00:00",hi=day+" "+snapshot.getString("through");
        indexRange(lo,hi);
        return db.rawQuery(HANDOVER_ITEMS,new String[]{lo,hi,lo,hi});
    }
    long dayNet(String day){
        String lo=day+" 00:00:00",hi=day+" 23:59:59";
        return number("SELECT coalesce((SELECT sum(total) FROM sale WHERE voided IS NULL AND stamp BETWEEN ? AND ?),0)"+
            " - coalesce((SELECT sum(amount) FROM refund WHERE stamp BETWEEN ? AND ?),0)"+
            " + coalesce((SELECT sum(paid) FROM history WHERE qty<0 AND stamp BETWEEN ? AND ?),0)",lo,hi,lo,hi,lo,hi);
    }
    static final class Totals {
        long sales,refunds,voided,count,refundCount,voidCount,unknown,imported,unknownEvents;
        final long[] methods=new long[METHODS.size()];
        final long[] bills=new long[METHODS.size()];
        Totals(JSONObject report) throws JSONException {
            JSONArray sums=report.getJSONArray("summary");
            for(int i=0;i<sums.length();i++){
                JSONObject entry=sums.getJSONObject(i);
                String kind=entry.getString("kind");
                long amount=entry.getLong("amount"),n=entry.getLong("n");
                if(kind.equals("Void")){voided+=amount;voidCount+=n;continue;}
                if(kind.equals("Refund")){refunds-=amount;refundCount+=n;}
                else{sales+=amount;count+=n;}
                int index=METHODS.indexOf(entry.getString("method"));
                if(index>=0)methods[index]+=amount;
                else{unknown+=amount;unknownEvents+=n;if(kind.equals("Sale"))imported+=n;}
                if(index>=0 && kind.equals("Sale"))bills[index]+=n;
            }
        }
    }
    static final String EVENTS="SELECT id AS id,stamp AS stamp,method AS method,total amount,CASE WHEN voided IS NULL THEN 'Sale' ELSE 'Void' END kind FROM sale WHERE stamp BETWEEN ? AND ? "+
            "UNION ALL SELECT r.sale,r.stamp,s.method,-r.amount,'Refund' FROM refund r JOIN sale s ON s.id=r.sale WHERE r.stamp BETWEEN ? AND ? "+
            "UNION ALL SELECT ref,stamp,'Unknown',paid,'Refund' FROM history WHERE qty<0 AND stamp BETWEEN ? AND ?";
    JSONObject report(JSONObject a) throws JSONException {
        String day=a.optString("day",now().substring(0,10));
        String end=a.optString("end",day);
        check(day.compareTo(end)<=0,"End date must be on or after start date");
        String lo=day+" 00:00:00",hi=end+" 23:59:59";
        boolean handover=a.optBoolean("handover");
        if(handover){
            String current=now(),cut=a.optString("cut","23:59");
            check(day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") && day.compareTo(current.substring(0,10))<=0,"Choose today or an earlier date");
            check(cut.matches("([01][0-9]|2[0-3]):[0-5][0-9]"),"Choose a valid time");
            hi=day+" "+cut+":59";
            if(hi.compareTo(current)>0)hi=current;
        }
        JSONObject result=new JSONObject().put("day",day).put("summary",query("SELECT method,kind,count(*) n,sum(amount) amount FROM ("+EVENTS+") GROUP BY method,kind",lo,hi,lo,hi,lo,hi));
        if(handover)return result.put("through",hi.substring(11));
        if(a.optBoolean("summaryOnly"))return result;
        if(a.optBoolean("trends"))return result.put("days",query(
            "SELECT substr(stamp,1,10) date,sum(CASE WHEN kind='Sale' THEN 1 ELSE 0 END) n,"+
            "sum(CASE WHEN kind='Void' THEN 0 ELSE amount END) net FROM ("+EVENTS+") GROUP BY 1 ORDER BY 1 DESC",lo,hi,lo,hi,lo,hi));
        return result.put("rows",query(EVENTS+" ORDER BY 2 DESC,1 DESC LIMIT 51 OFFSET ?",lo,hi,lo,hi,lo,hi,""+Math.max(0,a.optInt("offset"))));
    }
    static final String[] SECTIONS={"Sales","Refunds","Voids"};
    JSONArray entries(JSONObject snapshot,int section,int offset)throws JSONException{
        String date=snapshot.getString("day");
        String lo=date+" 00:00:00",hi=date+" "+snapshot.getString("through");
        if(section==0){
            if(offset==0)indexRange(lo,hi);
            return query(HANDOVER_ITEMS+" LIMIT 21 OFFSET ?",lo,hi,lo,hi,""+offset);
        }
        if(section==1)return query("SELECT s.id AS id,r.stamp AS stamp,s.method AS method,r.amount AS amount,r.reason AS reason,s.stamp AS original FROM refund r JOIN sale s ON s.id=r.sale WHERE r.stamp BETWEEN ? AND ? "+
            "UNION ALL SELECT ref,stamp,'Unknown',-paid,name,'Not in export' FROM history WHERE qty<0 AND stamp BETWEEN ? AND ? ORDER BY 2,1 LIMIT 21 OFFSET ?",lo,hi,lo,hi,""+offset);
        JSONArray rows=query("SELECT id,stamp,method,total amount,items,reason,voided FROM sale WHERE stamp BETWEEN ? AND ? AND voided IS NOT NULL ORDER BY stamp,id LIMIT 21 OFFSET ?",lo,hi,""+offset);
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            if(row.getLong("id")<0)row.put("items",detail(row.getString("id")).getJSONArray("items").toString());
        }
        return rows;
    }
    Object run(String action,JSONObject a) throws Exception {
        switch(action){
            case "search":return search(a);
            case "scan":long id=owner(a.getString("code"));return id==0?JSONObject.NULL:product(id);
            case "product":return editable(a.getLong("id"));
            case "categories":return query("SELECT category,count(*) n FROM product GROUP BY category ORDER BY n DESC");
            case "report":return report(a);
            case "sellers":return ranked(a.getString("day")+" 00:00:00",a.getString("end")+" 23:59:59",32,a.optInt("offset"),a.optBoolean("revenue"));
            case "entries":return entries(a.getJSONObject("snapshot"),a.getInt("section"),a.getInt("offset"));
            case "detail":return detail(a.getString("id"));
        }
        db.beginTransaction();
        try{
            Object result;
            if(action.equals("link")){
                long productId=a.getLong("id");
                String code=a.getString("code").trim();
                check(!code.isEmpty() && code.length()<=128,"Check barcode length");
                check(owner(code)==0,"Barcode already assigned");
                db.execSQL("INSERT INTO barcode(code,product) VALUES(?,?)",new Object[]{code,productId});
                result=product(productId);
            }else if(action.equals("save")){
                long id=save(a.optLong("id"),a.getString("name"),a.optString("category"),a.getLong("price"),codes(a.optString("codes")),false);
                if(a.has("deal")){
                    db.execSQL("DELETE FROM product_deal WHERE product=?",new Object[]{id});
                    if(!a.isNull("deal")){
                        long deal=a.getLong("deal");
                        check(deal>=0 && deal<a.getLong("price"),"Check product discount");
                        db.execSQL("INSERT INTO product_deal(product,price) VALUES(?,?)",new Object[]{id,deal});
                    }
                }
                if(a.has("costMills"))setCost(id,a.isNull("costMills")?null:a.getLong("costMills"));
                if(a.optLong("id")==0 && a.optBoolean("loose")){
                    long pack=a.optLong("pack");
                    if(pack!=0){
                        check(pack!=id && number("SELECT count(*) FROM product WHERE id=?",""+pack)==1,"Select an existing pack");
                        check(number("SELECT count(*) FROM loose WHERE product=? OR pack=?",""+pack,""+pack)==0,"A loose item already exists for this pack");
                    }
                    db.execSQL("INSERT INTO loose(product,pack) VALUES(?,?)",new Object[]{id,pack==0?null:Long.valueOf(pack)});
                }
                result=product(id);
            }else if(action.equals("checkout")) result=checkout(a);
            else{
                String id=a.getString("id"),reason=a.getString("reason").trim();
                JSONObject sale=detail(id);
                check(!sale.optBoolean("returned") && !sale.has("voided") && !reason.isEmpty(),"Check sale status and enter a reason");
                long refunded=sale.getLong("refunded");
                if(action.equals("void")){
                    check(refunded==0,"A refunded sale cannot be voided");
                    db.execSQL("UPDATE sale SET voided=?,reason=? WHERE id=?",new Object[]{now(),reason,id});
                }else{
                    check(action.equals("refund"),"Unknown action");
                    long amount=a.getLong("amount");
                    check(amount>0 && amount<=sale.getLong("total")-refunded,"Check remaining refundable amount");
                    db.execSQL("INSERT INTO refund(sale,stamp,amount,reason) VALUES(?,?,?,?)",new Object[]{id,now(),amount,reason});
                }
                result=detail(id);
            }
            db.setTransactionSuccessful();
            return result;
        }finally{db.endTransaction();}
    }
}
