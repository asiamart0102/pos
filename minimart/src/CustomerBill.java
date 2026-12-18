package sg.asiaminimart.pos;

import org.json.*;
import java.util.Locale;

// Only public checkout information is kept in the customer window.
final class CustomerBill {
    static final class Line {
        final String name, units, amount;
        final long qty, subtotal;
        Line(JSONObject item) throws JSONException {
            name=(item.optBoolean("loose")?"Loose · ":"")+item.getString("name");
            qty=item.getLong("qty");
            long price=item.getLong("price");
            subtotal=qty*price;
            units=qty+" × "+money(price);
            amount=money(subtotal);
        }
    }
    static String money(long n){return String.format(Locale.US,"$%,.2f",n/100.0);}
    final Line[] lines;
    final long count,total,tender;
    final boolean paid;
    final String method;
    CustomerBill(JSONObject data) throws JSONException {
        JSONArray items=data.getJSONArray("items");
        lines=new Line[items.length()];
        long sum=0,n=0;
        for(int i=0;i<lines.length;i++){
            Line line=new Line(items.getJSONObject(i));
            lines[i]=line;
            sum+=line.subtotal;
            n+=line.qty;
        }
        total=sum;
        count=n;
        method=data.optString("method","");
        paid=data.optBoolean("paid");
        tender=data.optLong("tender",total);
    }
}
