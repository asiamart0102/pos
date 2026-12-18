package sg.asiaminimart.pos;

import java.util.Locale;
import org.json.*;

// 42 columns at normal width, ESC/POS font A on 80 mm paper.
final class Receipt {
    private static final String CENTER="\033a\001",LEFT="\033a\000",BOLD="\033E\001",PLAIN="\033E\000";
    private static final String RULE="------------------------------------------\n";
    private static final String HEAVY="==========================================\n";
    static String money(long cents){return String.format(Locale.US,"%.2f",cents/100.0);}
    private static String pair(String left,String right){
        return left+String.format(Locale.US,"%"+Math.max(1,42-left.length())+"s",right)+"\n";
    }
    private static String wrap(String name){
        StringBuilder result=new StringBuilder();
        name=name.replaceAll("\\p{Cntrl}"," ").trim();
        while(name.length()>42){
            int cut=name.lastIndexOf(' ',42);
            if(cut<18)cut=42;
            result.append(name.substring(0,cut)).append('\n');
            name=name.substring(cut).trim();
        }
        return result.append(name).append('\n').toString();
    }
    interface Sink {void write(byte[] bytes)throws Exception;}
    static byte[] handover(JSONObject report)throws Exception {
        java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();
        handover(report,null,buffer::write);
        return buffer.toByteArray();
    }
    static void handover(JSONObject report,Store store,Sink sink)throws Exception {
        Store.Totals t=new Store.Totals(report);
        StringBuilder out=new StringBuilder("\033@").append(CENTER).append(BOLD)
            .append("\035!\021Asia Minimart\n\035!\000SALES HANDOVER\n").append(PLAIN)
            .append(LEFT).append(HEAVY).append(pair("Trading date",report.getString("day")))
            .append(pair("Period","00:00:00 - "+report.getString("through")))
            .append(pair("Printed",Store.now())).append(RULE)
            .append(pair("Sales ("+t.count+")",money(t.sales)))
            .append(pair("Refunds ("+t.refundCount+")",money(-t.refunds)))
            .append(pair("Voids excluded ("+t.voidCount+")",money(t.voided)))
            .append(HEAVY).append(BOLD).append("\035!\001")
            .append(pair("NET SALES SGD",money(t.sales-t.refunds))).append("\035!\000").append(PLAIN)
            .append(RULE).append(pair("PAYMENT METHOD","NET SGD")).append(RULE);
        for(int i=0;i<t.methods.length;i++)
            out.append(pair(Store.METHODS.get(i)+" ("+t.bills[i]+")",money(t.methods[i])));
        if(t.unknownEvents>0)out.append(pair("Unknown / Excel ("+t.imported+" lines)",money(t.unknown)));
        out.append(RULE).append("Cash excludes opening float.\n");
        for(int section=0;section<Store.SECTIONS.length;section++){
            if(!report.optBoolean(Store.SECTIONS[section]))continue;
            out.append(HEAVY).append(BOLD).append(Store.SECTIONS[section].toUpperCase(Locale.US))
                .append(" / SGD\n").append(PLAIN);
            if(section==0){
                out.append(pair("QTY x PRODUCT","GROSS BEFORE REFUNDS"));
                long units=0;
                String category=null;
                try(android.database.Cursor rows=store.handoverProducts(report)){
                    while(rows.moveToNext()){
                        if(!rows.getString(4).equals(category)){
                            category=rows.getString(4);
                            out.append(RULE).append(BOLD).append(wrap(category))
                               .append(pair("Subtotal ("+rows.getLong(5)+" units)",money(rows.getLong(6)))).append(PLAIN);
                        }
                        units+=rows.getLong(2);
                        String item=rows.getLong(2)+" x "+(rows.getLong(1)==1?"[Loose] ":"")+rows.getString(0).replaceAll("\\p{Cntrl}"," ");
                        String amount=money(rows.getLong(3));
                        if(item.length()+amount.length()<42)out.append(pair(item,amount));
                        else out.append(wrap(item)).append(pair("",amount));
                        if(out.length()>=4096){sink.write(out.toString().getBytes("US-ASCII"));out.setLength(0);}
                    }
                }
                out.append(RULE).append(pair("Total units sold",""+units));
                continue;
            }
            for(int offset=0;;offset+=20){
                JSONArray rows=store.entries(report,section,offset);
                if(offset==0 && rows.length()==0)out.append("None\n");
                for(int i=0;i<Math.min(20,rows.length());i++){
                    JSONObject r=rows.getJSONObject(i);
                    out.append(RULE).append(BOLD).append(pair(Store.reference(r.getLong("id"))+"  "+r.getString("stamp").substring(11),
                        money(r.getLong("amount")))).append(PLAIN).append(wrap(r.getString("method")));
                    if(section==1)out.append(pair("Original sale",r.getString("original")));
                    else{
                        JSONArray lines=new JSONArray(r.getString("items"));
                        for(int j=0;j<lines.length();j++){
                            JSONObject line=lines.getJSONObject(j);
                            long q=line.getLong("qty"),p=line.getLong("price");
                            out.append(wrap((line.optInt("loose")==1?"[Loose] ":"")+line.getString("name")))
                                .append(pair("  "+q+" x "+money(p),money(line.optLong("paid",q*p))));
                        }
                    }
                    if(section==2)out.append(pair("Voided",r.getString("voided")));
                    if(section!=0)out.append(wrap("Reason: "+r.optString("reason")));
                    if(out.length()>=4096){
                        sink.write(out.toString().getBytes("US-ASCII"));out.setLength(0);
                    }
                }
                if(rows.length()<=20)break;
            }
        }
        sink.write(out.append(RULE)
            .append("\nHanded over by  ________________________\n")
            .append("\nReceived by     ________________________\n\n\n\n\n\035V\001")
            .toString().getBytes("US-ASCII"));
    }
    static byte[] print(JSONObject sale)throws Exception {
        long id=sale.getLong("id"),total=sale.getLong("total"),paid=sale.getLong("tender");
        String method=sale.getString("method");
        StringBuilder out=new StringBuilder("\033@").append(CENTER).append(BOLD)
            .append("\035!\021Asia Minimart\n\035!\000").append(PLAIN)
            .append(id<0?(sale.optBoolean("returned")?"IMPORTED RETURN\n":"IMPORTED SALE LINE\n"):id==0?"TEST PRINT - NO SALE\n":"S A L E S   I N V O I C E\n").append(LEFT).append(HEAVY)
            .append(pair(id<0?"Excel "+Store.reference(id):String.format(Locale.US,"Invoice #%06d",id),sale.getString("stamp")));
        if(sale.has("voided"))out.append(CENTER).append(BOLD).append("*** VOID ***\n").append(PLAIN).append(LEFT);
        out.append(RULE).append(pair("ITEM / QTY x UNIT PRICE","AMOUNT (SGD)")).append(RULE);
        JSONArray items=sale.getJSONArray("items");
        long count=0;
        for(int i=0;i<items.length();i++){
            JSONObject item=items.getJSONObject(i);
            long qty=item.getLong("qty"),price=item.getLong("price");
            count+=qty;
            out.append(BOLD).append(wrap((item.optLong("loose")!=0?"[Loose] ":"")+item.getString("name"))).append(PLAIN)
               .append(pair("  "+qty+" x "+money(price),money(item.optLong("paid",qty*price))));
        }
        out.append(HEAVY).append(BOLD).append("\035!\001")
            .append(pair("TOTAL SGD",money(total))).append("\035!\000").append(PLAIN)
            .append(RULE).append(pair("Items",Long.toString(count))).append(pair(method,money(id<0?total:paid)));
        if(method.equals("Cash"))out.append(pair("Change",money(paid-total)));
        long refund=sale.optLong("refunded");
        if(refund>0)out.append(pair("Refunded",money(refund))).append(pair("Net paid",money(total-refund)));
        return out.append(RULE).append(CENTER).append(BOLD).append("Thank you for shopping with us!\n")
            .append(PLAIN).append("Please keep this receipt.\n\n\n\n\n\035V\001").toString().getBytes("US-ASCII");
    }
}
