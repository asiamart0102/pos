package sg.asiaminimart.pos;

import android.app.DatePickerDialog;
import android.widget.*;
import android.view.View;
import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;
import static sg.asiaminimart.pos.Basket.obj;

final class Trends extends Ui {
    private final Runnable back;
    private final SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
    private final SimpleDateFormat month=new SimpleDateFormat("MMMM yyyy",Locale.US);
    private Calendar start,end;
    private int mode,page;
    private boolean best,revenue;
    private JSONArray sellers;
    private JSONObject data;
    private Store.Totals totals;
    private long max;
    Trends(Register a,Calendar day,Runnable back){
        super(a);this.back=back;
        start=(Calendar)day.clone();end=(Calendar)day.clone();
    }
    private String date(Calendar c){return iso.format(c.getTime());}
    private JSONObject range(){return obj("day",date(start),"end",date(end),"trends",true);}
    void open(boolean showBest){
        best=showBest;page=0;sellers=null;
        a.action("report",range(),result->{
            data=(JSONObject)result;totals=new Store.Totals(data);
            if(best)rank();else render();
        });
    }
    private void rank(){
        a.action("sellers",obj("day",date(start),"end",date(end),"revenue",revenue,"offset",page*31),result->{
            sellers=(JSONArray)result;render();
        });
    }
    private long value(JSONObject s){return s.optLong(revenue?"amount":"qty");}
    private void turn(int delta){page+=delta;if(best)rank();else render();}
    private void select(int next,Calendar from,Calendar to){
        mode=next;start=(Calendar)from.clone();end=(Calendar)to.clone();
        if(mode==1){
            start.set(Calendar.DAY_OF_MONTH,1);
            end=(Calendar)start.clone();end.set(Calendar.DAY_OF_MONTH,end.getActualMaximum(Calendar.DAY_OF_MONTH));
        }
        open(best);
    }
    private void move(int delta){
        Calendar c=(Calendar)start.clone();
        c.add(mode==0?Calendar.DATE:Calendar.MONTH,delta);
        select(mode,c,c);
    }
    interface Pick{void selected(Calendar c);}
    private void pick(String title,Calendar initial,Pick pick){
        DatePickerDialog dialog=new DatePickerDialog(a,(p,y,m,d)->pick.selected(new GregorianCalendar(y,m,d)),
            initial.get(Calendar.YEAR),initial.get(Calendar.MONTH),initial.get(Calendar.DAY_OF_MONTH));
        dialog.setTitle(title);dialog.show();
    }
    private void custom(){
        pick("From date",start,from->pick("Through date",from,to->{
            if(to.before(from)){toast("Choose an end date on or after the start");return;}
            select(2,from,to);
        }));
    }
    private void tab(LinearLayout row,String label,boolean active,Runnable action){
        flex(row,active?primary(label,action):btn(label,action),1,row.getChildCount()==0?0:6);
    }
    private void bar(LinearLayout b,long n){
        if(max==0 || n==0)return;
        LinearLayout line=add(b,row(),5);
        line.setBackground(box(BG,0,3));
        line.setWeightSum(1);
        View fill=new View(a);fill.setBackground(box(n<0?RED:GREEN,0,3));
        place(line,fill,0,dp(5),Math.max(.004f,(float)Math.abs(n)/max),0);
    }
    private void render(){
        LinearLayout b=panel(best?"Best sellers":"Sales trends",810);
        LinearLayout tabs=add(b,row(),0);
        tab(tabs,"Daily",mode==0,()->select(0,start,start));
        tab(tabs,"Monthly",mode==1,()->select(1,start,start));
        tab(tabs,"Date range",mode==2,this::custom);
        LinearLayout dates=add(b,row(),8);
        if(mode==2)flex(dates,btn(date(start)+"   –   "+date(end),this::custom),1,0);
        else{
            add(dates,btn("‹",()->move(-1)),0);
            flex(dates,btn(mode==1?month.format(start.getTime()):date(start),
                ()->pick(mode==1?"Pick any day in the month":"Select day",start,c->select(mode,c,c))),1,6);
            add(dates,btn("›",()->move(1)),6);
        }
        Calendar now=Calendar.getInstance();
        add(dates,btn(mode==1?"This month":"Today",()->select(mode==1?1:0,now,now)),6);
        LinearLayout summary=block(b);
        metric(summary,"Sales ("+totals.count+")",money(totals.sales));
        metric(summary,"Refunds",money(totals.refunds));
        metric(summary,"Net sales",money(totals.sales-totals.refunds));
        if(totals.imported>0)add(b,hint("Includes "+totals.imported+" imported item lines. Each line counts as one sale."),8);
        LinearLayout tabs2=add(b,row(),10);
        tab(tabs2,"Daily breakdown",!best,()->{best=false;page=0;render();});
        tab(tabs2,"Best sellers",best,()->{best=true;page=0;rank();});
        LinearLayout body=add(b,column(),4);
        JSONArray days=data.optJSONArray("days");
        int size=best?sellers.length():days.length();
        if(best){
            LinearLayout sorts=add(body,row(),6);
            tab(sorts,"Units sold ↓",!revenue,()->{revenue=false;page=0;rank();});
            tab(sorts,"Gross sales ↓",revenue,()->{revenue=true;page=0;rank();});
            add(body,hint("Voids excluded. Refunds are recorded by amount and cannot be assigned to products."),10);
            if(page==0)max=size==0?0:value(sellers.optJSONObject(0));
        }else{
            add(body,hint("Days with activity   ·   Net sales after refunds   ·   Voids excluded"),8);
            max=0;
            for(int i=0;i<size;i++)max=Math.max(max,Math.abs(days.optJSONObject(i).optLong("net")));
        }
        if(size==0)add(body,hint("No sales activity for this period."),12);
        int first=best?0:page*31;
        for(int i=first;i<Math.min(size,first+31);i++){
            if(best){
                JSONObject s=sellers.optJSONObject(i);
                pair(body,(page*31+i+1)+".  "+Basket.label(s),s.optLong("qty")+" units   ·   "+money(s.optLong("amount")));
                bar(body,value(s));
            }else{
                JSONObject d=days.optJSONObject(i);
                pair(body,d.optString("date")+"    ·    "+d.optLong("n")+" sales",money(d.optLong("net")));
                bar(body,d.optLong("net"));
            }
        }
        LinearLayout nav=add(b,row(),16);
        flex(nav,btn("Back to sales",back),1,0);
        if(page>0)flex(nav,btn("Previous",()->turn(-1)),1,6);
        if(size>first+31)flex(nav,btn("Next",()->turn(1)),1,6);
    }
}
