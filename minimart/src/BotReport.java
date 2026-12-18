package sg.asiaminimart.pos;

import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

final class BotReport {
    static final String HELP="Asia Minimart · SGD\n/today /yesterday /month /profit /top10 /refunds /compare /report\n"+
        "For a date use /report 2026-09-10, /profit, /top10, /refunds or /compare with YYYY-MM-DD. For a month use /month YYYY-MM. Compare uses the previous day.";
    private static String cash(long value){return Receipt.money(value);}
    static String previous(String day)throws Exception{
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        Calendar c=Calendar.getInstance();c.setTime(f.parse(day));c.add(Calendar.DATE,-1);
        return f.format(c.getTime());
    }
    static String reply(Store s,String input,String today)throws Exception{
        String[] parts=input.trim().split("\\s+");
        String cmd=parts[0].toLowerCase(Locale.US);
        boolean month=cmd.equals("/month");
        if(!Arrays.asList("/today","/yesterday","/report","/profit","/top10","/refunds","/compare","/month").contains(cmd))return HELP;
        if(parts.length>2 || (parts.length==2 && (cmd.equals("/today")||cmd.equals("/yesterday"))))return HELP;
        String day=cmd.equals("/yesterday")?previous(today):today;
        if(parts.length==2)day=parts[1];
        else if(month)day=day.substring(0,7);
        if(month)day+="-01";
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);f.setLenient(false);
        if(!day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || f.parse(day,new java.text.ParsePosition(0))==null)return HELP;
        String end=day;
        if(month){
            Calendar c=Calendar.getInstance();c.setTime(f.parse(day));
            c.set(Calendar.DATE,c.getActualMaximum(Calendar.DATE));end=f.format(c.getTime());
        }
        String lo=day+" 00:00:00",hi=end+" 23:59:59";
        StringBuilder out=new StringBuilder("Asia Minimart · SGD · ").append(month?day.substring(0,7):day).append("\nAll sales");
        if(cmd.equals("/top10")){
            out.append(" · Units sold before returns");
            products(out,s.grouped(lo,hi,10,0));
            return out.toString();
        }
        if(cmd.equals("/profit")){
            s.indexRange(lo,hi);
            JSONObject p=s.query("SELECT count(*) n,count(c.mills) known,sum(l.gross*10-l.qty*c.mills) profit"+
                Store.LINES+"LEFT JOIN product_cost c ON c.product=l.product"+Store.RANGE,lo,hi).getJSONObject(0);
            JSONObject h=s.query("SELECT count(*) n,count(nullif(h.profit,'')) known,CAST(sum(CAST(h.profit AS REAL)) AS TEXT) profit "+
                "FROM history h JOIN sale s ON s.id=h.ref"+Store.RANGE,lo,hi).getJSONObject(0);
            long known=p.optLong("known")+h.optLong("known");
            out.append(" · Estimated gross profit before refunds\nCurrent costs or Excel profit available for ").append(known).append("/").append(p.optLong("n")+h.optLong("n")).append(" lines");
            if(known>0)out.append("\nKnown lines only  ").append(String.format(Locale.US,"%.2f",p.optLong("profit")/1000.0+h.optDouble("profit",0)));
            return out.toString();
        }
        if(cmd.equals("/compare")){
            String prior=previous(day);
            out.append("\n").append(day).append("  ").append(cash(s.dayNet(day))).append("\n").append(prior).append("  ").append(cash(s.dayNet(prior)));
            return out.toString();
        }
        Store.Totals t=new Store.Totals(s.report(new JSONObject().put("day",day).put("end",end).put("summaryOnly",true)));
        boolean refunds=cmd.equals("/refunds");
        if(!refunds)out.append("\nSales (").append(t.count).append(")  ").append(cash(t.sales));
        out.append("\nRefunds (").append(t.refundCount).append(")  ").append(cash(t.refunds))
           .append("\nVoids (").append(t.voidCount).append(")  ").append(cash(t.voided));
        if(!refunds)out.append("\nNet sales  ").append(cash(t.sales-t.refunds));
        if(cmd.equals("/report") || month)for(int i=0;i<t.methods.length;i++)
            out.append("\n").append(Store.METHODS.get(i)).append(" (").append(t.bills[i]).append(")  ").append(cash(t.methods[i]));
        if(!refunds && t.unknownEvents>0)out.append("\nUnknown payment · Excel (").append(t.imported).append(" sales lines)  ").append(cash(t.unknown));
        return out.toString();
    }
    private static void products(StringBuilder out,JSONArray rows)throws JSONException{
        if(rows.length()==0)out.append("\nNo sales");
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String name=row.getString("name").replaceAll("\\p{Cntrl}"," ");
            out.append("\n").append(i+1).append(". ").append(row.getLong("qty")).append(" × ")
               .append(row.optInt("loose")==1?"Loose · ":"").append(name,0,Math.min(90,name.length()));
        }
    }
}
