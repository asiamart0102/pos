package sg.asiaminimart.pos;

import android.app.*;
import android.widget.*;
import java.util.*;
import java.text.*;
import org.json.*;
import static sg.asiaminimart.pos.Basket.*;

final class SaleScreens extends Ui {
    private final Basket cart;
    private final Till till;
    private final Calendar day=Calendar.getInstance();
    private final SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
    private int page;
    SaleScreens(Register a,Till till){super(a);this.till=till;cart=till.cart;}
    void methods(){
        LinearLayout b=panel("Record payment",430);
        for(String method:Store.METHODS)if(!method.equals("Cash"))
            add(b,btn(method,()->payment(method)),10);
    }
    void payment(String method){
        long due=cart.total();
        if(cart.size()==0)return;
        String token=UUID.randomUUID().toString();
        boolean cash=method.equals("Cash");
        LinearLayout b=panel(method+" payment",485);
        LinearLayout top=block(b);
        flex(top,text("Total due",17,INK,true),1,0);
        add(top,text(money(due),28,GREEN,true),0);
        a.customer.update(cart.customer(method,false,due));
        a.onClose=()->a.customer.update(cart.customer("",false,cart.total()));
        EditText tender=cash?field(b,"Cash received",Receipt.money(due),DECIMAL):null;
        if(cash){
            LinearLayout quick=add(b,row(),10);
            flex(quick,btn("Exact",()->tender.setText(Receipt.money(due))),1,0);
            for(int n:new int[]{500,1000,2000,5000,10000})if(n>due && quick.getChildCount()<4)
                flex(quick,btn("$"+n/100,()->tender.setText(Receipt.money(n))),1,6);
            LinearLayout change=add(b,row(),16);
            flex(change,text("Change",17,INK,true),1,0);
            TextView amount=add(change,text("$0.00",24,GREEN,true),0);
            watch(tender,()->{
                try{
                    long diff=cents(val(tender))-due;
                    amount.setTextColor(diff<0?RED:GREEN);
                    amount.setText(diff<0?"Short "+money(-diff):money(diff));
                }catch(IllegalArgumentException e){amount.setText("—");}
            });
        }else add(b,hint("Confirm payment separately. This records the sale only."),16);
        add(b,primary("Record "+method+"  ·  "+money(due),()->{
            long paid=cash?cents(val(tender)):due;
            JSONObject request=cart.checkout(method,paid,token);
            a.commit(request,sale->{
                a.onClose=null;
                a.customer.update(cart.customer(method,true,paid));
                cart.clear();till.render();
                receipt((JSONObject)sale);
            });
        }),18);
    }
    private void receipt(JSONObject sale){
        long id=sale.optLong("id");
        LinearLayout b=panel("Print receipt?",480);
        add(b,hint("Sale #"+id+" saved  ·  "+sale.optString("method")+"  ·  "+money(sale.optLong("total"))),6);
        if("Cash".equals(sale.optString("method"))){
            LinearLayout line=block(b);
            flex(line,text("Change",18,INK,true),1,0);
            add(line,text(money(sale.optLong("tender")-sale.optLong("total")),28,GREEN,true),4);
        }
        if(sale.has("warning"))add(b,text(sale.optString("warning"),15,RED,true),12);
        LinearLayout actions=add(b,row(),18);
        flex(actions,primary("No, next sale",this::close),1,0);
        flex(actions,btn("Print receipt",()->print(id)),1,10);
    }
    private void print(long id){
        a.action("print",obj("id",id),out->{close();toast("Receipt sent");});
    }
    void today(){day.setTime(new Date());page=0;report();}
    void onDate(String date){
        String[] parts=date.split("-");
        day.set(Integer.parseInt(parts[0]),Integer.parseInt(parts[1])-1,Integer.parseInt(parts[2]));
        page=0;report();
    }
    private void move(int n){day.add(Calendar.DATE,n);page=0;report();}
    private void pick(){
        new DatePickerDialog(a,(picker,y,m,d)->{
            day.set(y,m,d);page=0;report();
        },day.get(Calendar.YEAR),day.get(Calendar.MONTH),day.get(Calendar.DAY_OF_MONTH)).show();
    }
    private void report(){
        String date=format.format(day.getTime());
        a.action("report",obj("day",date,"offset",page*50),data->{
            JSONObject result=(JSONObject)data;
            LinearLayout b=panel("Daily sales",780);
            LinearLayout dates=add(b,row(),0);
            add(dates,btn("‹",()->move(-1)),0);
            flex(dates,btn(date,this::pick),1,6);
            add(dates,btn("›",()->move(1)),6);
            add(dates,btn("Today",this::today),6);
            LinearLayout reports=add(b,row(),12);
            flex(reports,primary("Sales trends",()->new Trends(a,day,this::report).open(false)),1,0);
            flex(reports,btn("Best sellers",()->new Trends(a,day,this::report).open(true)),1,6);
            flex(reports,btn("Print handover",()->handover(date,"23:59")),1,6);
            LinearLayout history=add(b,row(),8);
            flex(history,btn("Import sales (.xls)",()->a.chooseFile(3)),1,0);
            flex(history,btn("All sales history",()->new HistoryScreen(a).open("")),1,6);
            Store.Totals t=new Store.Totals(result);
            long sales=t.sales,refunds=t.refunds,voided=t.voided;
            long[] methods=t.methods;
            LinearLayout totals=block(b);
            metric(totals,"Sales",money(sales));metric(totals,"Refunds",money(refunds));metric(totals,"Net",money(sales-refunds));
            LinearLayout breakdown=add(b,row(),16);
            for(int i=0;i<methods.length;i++){
                if(i==2&&width()<610)breakdown=add(b,row(),10);
                metric(breakdown,Store.METHODS.get(i),money(methods[i]));
            }
            if(t.unknownEvents>0)pair(b,"Unknown payment · Excel",money(t.unknown));
            add(b,hint("Voided "+money(voided)+"  ·  excluded from sales"),14);
            JSONArray rows=result.getJSONArray("rows");
            if(rows.length()==0)add(b,hint("No transactions recorded on this day."),18);
            list(b,rows,50,r->{
                String kind=r.optString("kind");
                LinearLayout item=pair(b,Store.reference(r.optLong("id"))+"    "+r.optString("stamp").substring(11)+"   ·   "+r.optString("method")+"   ·   "+kind,money(r.optLong("amount"))+"   ›");
                clickable(item,kind.equals("Sale")?WHITE:0xfffff3ef,LINE,()->detail(r.optLong("id")));pad(item,14,16);
            });
            LinearLayout pages=add(b,row(),14);
            if(page>0)flex(pages,btn("Previous",()->{page--;report();}),1,0);
            if(rows.length()>50)flex(pages,btn("Next",()->{page++;report();}),1,6);
        });
    }
    private void handover(String date,String cut){
        handover(date,cut,null);
    }
    private void handover(String date,String cut,JSONObject previous){
        a.action("report",obj("day",date,"handover",true,"cut",cut),data->{
            JSONObject snapshot=(JSONObject)data;
            for(String key:Store.SECTIONS)snapshot.put(key,previous==null || previous.optBoolean(key,true));
            preview(snapshot);
        });
    }
    private void preview(JSONObject snapshot)throws Exception{
            String date=snapshot.getString("day");
            Store.Totals t=new Store.Totals(snapshot);
            String end=snapshot.getString("through");
            LinearLayout b=panel("Sales handover",640);
            add(b,text(date+"   ·   00:00:00 – "+end,19,INK,true),2);
            LinearLayout range=add(b,row(),12);
            boolean today=date.equals(Store.now().substring(0,10));
            flex(range,btn(today?"Up to now":"Full day",()->handover(date,"23:59",snapshot)),1,0);
            flex(range,btn("Set cutoff time",()->new TimePickerDialog(a,(picker,h,m)->
                handover(date,String.format(Locale.US,"%02d:%02d",h,m),snapshot),
                Integer.parseInt(end.substring(0,2)),Integer.parseInt(end.substring(3,5)),true).show()),1,8);
            add(b,hint("Includes the selected minute, up to the current time."),8);
            LinearLayout summary=block(b);
            metric(summary,"Sales ("+t.count+")",money(t.sales));
            metric(summary,"Refunds ("+t.refundCount+")",money(t.refunds));
            metric(summary,"Net",money(t.sales-t.refunds));
            add(b,hint("Voids excluded ("+t.voidCount+")   "+money(t.voided)),10);
            for(int i=0;i<t.methods.length;i++)pair(b,Store.METHODS.get(i)+" ("+t.bills[i]+")",money(t.methods[i]));
            if(t.unknownEvents>0)pair(b,"Unknown payment · Excel ("+t.imported+" sales lines)",money(t.unknown));
            add(b,hint("Net by payment method. Cash excludes opening float."),10);
            add(b,text("Include details on printout",18,INK,true),18);
            add(b,hint("Sales combine all payment methods by product. Quantities are before refunds. Uncheck all three for totals only."),6);
            long[] counts={t.count,t.refundCount,t.voidCount};
            for(int i=0;i<counts.length;i++){
                final int section=i;
                String name=Store.SECTIONS[i];
                LinearLayout line=add(b,row(),6);
                CheckBox box=flex(line,new CheckBox(a),1,0);
                box.setText("Print "+name.toLowerCase(Locale.US)+" ("+counts[i]+")");box.setTextSize(16);box.setTextColor(INK);
                box.setChecked(snapshot.optBoolean(name));
                box.setOnCheckedChangeListener((v,checked)->{
                    try{snapshot.put(name,checked);}catch(JSONException e){toast(e.getMessage());}
                });
                if(counts[i]>0)add(line,btn("View "+name.toLowerCase(Locale.US),()->entries(snapshot,section,0)),6);
            }
            LinearLayout actions=add(b,row(),16);
            flex(actions,btn("Back to sales",this::report),1,0);
            flex(actions,primary("Print report",()->{
                try{a.action("printHandover",new JSONObject(snapshot.toString()),ok->toast("Handover sent to printer"));}
                catch(JSONException e){toast(e.getMessage());}
            }),1,8);
    }
    private void entries(JSONObject snapshot,int section,int offset){
        a.action("entries",obj("snapshot",snapshot,"section",section,"offset",offset),data->{
            JSONArray rows=(JSONArray)data;
            LinearLayout b=panel("Handover · "+Store.SECTIONS[section],680);
            add(b,hint(snapshot.getString("day")+"   ·   Through "+snapshot.getString("through")),0);
            if(section==0)add(b,hint("Category totals · All payment methods · Gross sales before refunds"),6);
            add(b,btn("Back to handover",()->{
                try{preview(snapshot);}catch(Exception e){toast(e.getMessage());}
            }),10);
            String category=null;
            for(int i=0;i<Math.min(20,rows.length());i++){
                JSONObject r=rows.getJSONObject(i);
                if(section==0){
                    if(!r.getString("category").equals(category)){
                        category=r.getString("category");
                        LinearLayout header=pair(b,category+"  ·  "+r.getLong("units")+" units",money(r.getLong("subtotal")));
                        pad(header,12,12).setBackground(box(MINT,0,10));
                    }
                    pair(b,r.getLong("qty")+" × "+label(r),money(r.getLong("amount")));
                    continue;
                }
                LinearLayout head=pair(b,Store.reference(r.getLong("id"))+"   ·   "+r.getString("stamp").substring(11)+"   ·   "+r.getString("method"),money(r.getLong("amount")));
                pad(head,12,12).setBackground(box(section==0?MINT:0xfffff1f1,0,10));
                if(section==1)add(b,hint("Original sale   "+r.getString("original")),8);
                else list(b,new JSONArray(r.getString("items")),Integer.MAX_VALUE,p->
                    pair(b,p.optInt("qty")+" × "+label(p)+"  @ "+money(p.optLong("price")),money(p.optLong("paid",p.optLong("price")*p.optInt("qty")))));
                if(section==2)add(b,hint("Voided   "+r.getString("voided")),8);
                if(section!=0)add(b,text("Reason · "+r.optString("reason"),15,RED,false),6);
            }
            LinearLayout nav=add(b,row(),10);
            if(offset>0)flex(nav,btn("Previous",()->entries(snapshot,section,offset-20)),1,0);
            if(rows.length()>20)flex(nav,btn("Next",()->entries(snapshot,section,offset+20)),1,6);
        });
    }
    private void detail(long id){a.action("detail",obj("id",id),data->show((JSONObject)data));}
    private void show(JSONObject s){
        long id=s.optLong("id"),total=s.optLong("total"),refunded=s.optLong("refunded");
        LinearLayout b=panel((s.optBoolean("returned")?"Return ":"Sale ")+Store.reference(id),720);
        if(s.optBoolean("imported")){
            JSONObject line=s.optJSONArray("items").optJSONObject(0);
            add(b,hint("Excel item line · "+line.optString("cashier")+" · "+line.optString("code")+" · "+line.optString("category")),6);
            add(b,hint("No original bill number or payment method. Adjustments apply to this line only."),6);
        }
        add(b,hint(s.optString("stamp")+"  ·  "+s.optString("method")),4);
        list(b,s.optJSONArray("items"),Integer.MAX_VALUE,p->pair(b,p.optInt("qty")+" × "+label(p),money(p.optLong("paid",p.optLong("price")*p.optInt("qty")))));
        LinearLayout summary=block(b);metric(summary,"Total",money(total));
        if(refunded>0)metric(summary,"Refunded",money(refunded));
        if(s.has("voided"))add(b,text("Voided "+s.optString("voided")+"  ·  "+s.optString("reason"),16,RED,true),12);
        list(b,s.optJSONArray("refunds"),Integer.MAX_VALUE,r->add(b,text("Refund "+money(r.optLong("amount"))+"  ·  "+r.optString("stamp")+"  ·  "+r.optString("reason"),15,RED,false),10));
        LinearLayout buttons=add(b,row(),16);
        flex(buttons,btn("Back to sales",this::report),1,0);
        flex(buttons,primary(id<0?"Print line":"Reprint",()->print(id)),1,8);
        if(!s.has("voided") && !s.optBoolean("returned")){
            LinearLayout actions=add(b,row(),12);
            if(refunded==0)flex(actions,danger("Void sale",()->correct(s,false)),1,0);
            if(refunded<total)flex(actions,btn("Refund",()->correct(s,true)),1,8);
        }
    }
    private void correct(JSONObject sale,boolean refund){
        long id=sale.optLong("id"),left=sale.optLong("total")-sale.optLong("refunded");
        LinearLayout b=panel((refund?"Record refund":"Void sale")+" "+Store.reference(id),490);
        add(b,hint(refund?"Only records the refund. Return funds separately.":"Removes "+money(left)+" from the original day’s sales and preserves the record."),4);
        EditText amount=refund?field(b,"Amount to refund",Receipt.money(left),DECIMAL):null;
        EditText reason=field(b,"Reason","",TEXT);
        add(b,danger(refund?"Confirm refund":"Confirm void",()->{
            Store.check(!val(reason).isEmpty(),"Enter a reason");
            a.action(refund?"refund":"void",obj("id",id,"reason",val(reason),"amount",refund?cents(val(amount)):0),
                data->show((JSONObject)data));
        }),16);
    }
}
