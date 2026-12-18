package sg.asiaminimart.pos;

import java.io.File;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

final class History {
    private final Store store;
    History(Store store){this.store=store;}

    private static long scaled(String value,int places){
        Store.check(value.matches("-?[0-9]{1,9}(\\.[0-9]{1,6})?"),"Invalid sales amount");
        try{return new BigDecimal(value).movePointRight(places).longValueExact();}
        catch(ArithmeticException e){throw new IllegalArgumentException("Unexpected decimal precision");}
    }
    JSONObject load(File file,boolean save)throws Exception{
        Store.check(file!=null,"Choose a sales workbook");
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);
        format.setLenient(false);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        store.db.beginTransaction();
        try{
            long last=store.number("SELECT coalesce(max(rowid),0) FROM history");
            // Number identical lines within this export to retain repeated items on one bill.
            store.db.execSQL("CREATE TEMP TABLE occurrences(k TEXT PRIMARY KEY,n INTEGER)");
            int[] count={0};
            String[] dates={null,null};
            SalesXls.read(file,r->{
                String stamp=r[0];
                Store.check(stamp.length()==19 && format.parse(stamp,new java.text.ParsePosition(0))!=null,"Invalid date");
                Store.check(!r[3].isEmpty(),"Missing product");
                boolean refund=r[10].equals("退货");
                Store.check(refund || r[10].equals("销售"),"Unknown sale type");
                long price=scaled(r[5],2),qty=scaled(r[6],0),total=scaled(r[7],2),paid=scaled(r[8],2);
                Store.check(price>=0 && (refund?qty<0 && paid<=0:qty>0 && paid>=0),"Check quantity and amount");
                String key=new JSONArray(Arrays.asList(stamp,r[1],r[2],r[3],r[4],price,qty,total,paid,r[9],r[10])).toString();
                store.db.execSQL("INSERT OR REPLACE INTO occurrences VALUES(?,coalesce((SELECT n FROM occurrences WHERE k=?),0)+1)",new Object[]{key,key});
                store.db.execSQL("INSERT OR IGNORE INTO history SELECT ?,?,?,?,?,?,?,?,?,?,?,n,NULL FROM occurrences WHERE k=?",
                    new Object[]{stamp,r[1],r[2],r[3],r[4],price,qty,total,paid,r[9],r[10],key});
                count[0]++;
                if(dates[0]==null || stamp.compareTo(dates[0])<0)dates[0]=stamp;
                if(dates[1]==null || stamp.compareTo(dates[1])>0)dates[1]=stamp;
            });
            store.db.execSQL("DROP TABLE occurrences");
            JSONObject preview=store.query("SELECT count(*) added,sum(paid) net FROM history WHERE rowid>?",String.valueOf(last)).getJSONObject(0);
            preview.put("first",dates[0].substring(0,10)).put("last",dates[1].substring(0,10)).put("lines",count[0]);
            if(save){store.integrate(last);store.db.setTransactionSuccessful();}
            return preview;
        }finally{store.db.endTransaction();}
    }

    JSONObject report(String month)throws JSONException{
        String lo=month.isEmpty()?"0000-01-01 00:00:00":month+"-01 00:00:00";
        String hi=month.isEmpty()?"9999-12-31 23:59:59":month+"-31 23:59:59";
        String where=" FROM ("+Store.EVENTS+") WHERE kind!='Void' ";
        String[] args={lo,hi,lo,hi,lo,hi};
        JSONObject data=store.query("SELECT min(substr(stamp,1,10)) first,max(substr(stamp,1,10)) last,"+
            "count(*) lines,count(distinct substr(stamp,1,10)) days,sum(amount) net,"+
            "sum(case when kind='Refund' then -amount else 0 end) refunds"+where,args).getJSONObject(0);
        int width=month.isEmpty()?7:10;
        data.put("periods",store.query("SELECT substr(stamp,1,"+width+") period,sum(amount) net"+where+
            "GROUP BY period ORDER BY period DESC LIMIT "+(width==7?12:31),args));
        data.put("products",store.grouped(lo,hi,10,0));
        data.put("units",store.number("SELECT sum(qty) FROM ("+Store.PRODUCT_ROWS+")",lo,hi,lo,hi));
        return data;
    }
}
