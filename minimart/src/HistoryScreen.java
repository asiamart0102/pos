package sg.asiaminimart.pos;

import android.app.DatePickerDialog;
import android.widget.LinearLayout;
import java.util.*;
import org.json.*;

final class HistoryScreen extends Ui {
    HistoryScreen(Register a){super(a);}
    void preview(JSONObject p,Runnable cleanup){
        LinearLayout b=panel("Import sales history",560);
        a.onClose=cleanup;
        int added=p.optInt("added");
        add(b,text(p.optString("first")+"   –   "+p.optString("last"),19,INK,true),6);
        pair(b,"New lines",String.valueOf(added));
        pair(b,"Already saved",String.valueOf(p.optInt("lines")-added));
        pair(b,"New net sales",money(p.optLong("net")));
        add(b,hint("Added to Sales, trends and handovers with payment unknown. Each Excel line counts separately. Check for overlap with existing register sales."),14);
        if(added>0)add(b,primary("Save "+added+" lines",a::saveHistory),16);
        else add(b,primary("View all sales",()->open("")),16);
        add(b,btn("Cancel",this::close),6);
    }
    void open(String month){
        a.history(month,result->render(month,(JSONObject)result));
    }
    private void pick(String initial){
        Calendar c=Calendar.getInstance();
        if(initial.length()>=7)c.set(Integer.parseInt(initial.substring(0,4)),Integer.parseInt(initial.substring(5,7))-1,1);
        DatePickerDialog picker=new DatePickerDialog(a,(view,y,m,d)->open(String.format(Locale.US,"%04d-%02d",y,m+1)),
            c.get(Calendar.YEAR),c.get(Calendar.MONTH),1);
        picker.setTitle("Choose any date in the month");picker.show();
    }
    private void render(String month,JSONObject data){
        LinearLayout b=panel("All sales history",740);
        boolean all=month.isEmpty();
        LinearLayout tabs=add(b,row(),0);
        flex(tabs,all?primary("All dates",()->open("")):btn("All dates",()->open("")),1,0);
        flex(tabs,btn(all?"Choose month":month,()->pick(all?data.optString("last"):month)),1,6);
        flex(tabs,btn("Import .xls",()->a.chooseFile(3)),1,6);
        if(data.optInt("lines")==0){
            add(b,hint(all?"No sales yet. Record a sale or import a workbook.":"No sales for this month."),18);
            return;
        }
        add(b,hint(data.optString("first")+"   –   "+data.optString("last")+"   ·   "+data.optInt("days")+" active days   ·   "+data.optInt("lines")+" lines"),14);
        LinearLayout totals=block(b);
        metric(totals,"Net sales",money(data.optLong("net")));
        metric(totals,"Returns",money(data.optLong("refunds")));
        metric(totals,"Units sold",String.valueOf(data.optLong("units")));
        add(b,hint("Register and Excel combined. Units exclude voids and are counted before refunds. Tap a day to view its sales."),8);
        add(b,text("Top 10 products by units sold",18,INK,true),18);
        list(b,data.optJSONArray("products"),10,p->pair(b,Basket.label(p),p.optLong("qty")+" units   ·   "+money(p.optLong("amount"))));
        add(b,text(all?"Monthly net sales · latest 12 active months":"Daily net sales",18,INK,true),18);
        list(b,data.optJSONArray("periods"),31,p->{
            String date=p.optString("period");
            LinearLayout line=pair(b,date+"  ›",money(p.optLong("net")));
            line.setOnClickListener(v->{if(all)open(date);else new SaleScreens(a,a.till).onDate(date);});
        });
    }
}
