package sg.asiaminimart.pos;

import android.app.Dialog;
import android.text.InputType;
import android.widget.*;
import org.json.*;
import static sg.asiaminimart.pos.Basket.*;

final class Products extends Ui {
    final Till till;
    private int lookupVersion;
    Products(Register a,Till till){super(a);this.till=till;}

    void missing(String code){
        LinearLayout b=panel("Add product/search product",690);
        add(b,text("Unknown barcode   "+code,17,INK,true),4);
        add(b,primary("+ Add product",()->create(code,false,0)),14);
        EditText input=field(b,"Search product","",TEXT);
        input.setHint("Name or existing barcode");
        add(b,hint("Tap a match to save the new barcode and add it to the bill."),10);
        LinearLayout results=add(b,column(),4);
        Dialog dialog=a.panel;
        Runnable search=()->lookup(dialog,code,results,val(input),0);
        watch(input,()->{lookupVersion++;input.removeCallbacks(search);input.postDelayed(search,160);});
        search.run();
    }
    private void lookup(Dialog dialog,String code,LinearLayout results,String q,int offset){
        if(a.panel!=dialog)return;
        int ticket=++lookupVersion;
        a.read("search",obj("q",q,"offset",offset),value->{
            if(a.panel!=dialog||ticket!=lookupVersion)return;
            JSONArray data=(JSONArray)value;
            results.removeAllViews();
            if(data.length()==0)add(results,hint("No matching products"),12);
            list(results,data,16,p->{
                LinearLayout row=add(results,pad(row(),12,12),6);
                LinearLayout details=flex(row,column(),1,0);
                add(details,text(label(p),16,INK,true),0);
                add(details,hint(p.optString("code")+"  ·  "+p.optString("category")),4);
                add(row,text(money(p.optLong("deal",p.optLong("price"))),17,GREEN,true),5);
                clickable(row,WHITE,LINE,()->link(p.optLong("id"),code));
            });
            LinearLayout pages=add(results,row(),10);
            if(offset>0)flex(pages,btn("Previous",()->lookup(dialog,code,results,q,offset-16)),1,0);
            if(data.length()>16)flex(pages,btn("Next",()->lookup(dialog,code,results,q,offset+16)),1,6);
        });
    }
    private void link(long id,String code){
        a.action("link",obj("id",id,"code",code),result->{till.put((JSONObject)result);till.reload();});
    }
    void edit(long id){
        a.action("product",obj("id",id),p->editor((JSONObject)p,"",false,0));
    }
    void create(String code,boolean loose,long pack){
        if(pack==0)editor(obj("category",till.selectedCategory()),code,loose,0);
        else a.action("product",obj("id",pack),value->{
            JSONObject p=(JSONObject)value;
            editor(obj("name",p.optString("name")+" - 1 packet","category",p.optString("category")),"",true,pack);
        });
    }
    private void editor(JSONObject p,String code,boolean loose,long pack){
        long id=p.optLong("id");
        boolean one=loose||single(p);
        LinearLayout body=panel(one?(id>0?"Edit loose item":"Create loose item"):(id>0?"Edit product":"Add product"),540);
        if(id>0&&!one){
            long child=p.optLong("singleId");
            add(body,button(child>0?"Edit loose item":"+ Create loose item from this pack",MINT,GREEN,()->{
                if(child>0)edit(child);else create("",true,id);
            }),0);
        }
        if(one)add(body,hint("Set the name and price for one unit. No barcode needed."+
            (pack>0?" The full pack keeps its price and barcode.":"")),4);
        EditText name=field(body,one?"Single item name":"Product name",p.optString("name"),TEXT);
        LinearLayout fields=add(body,row(),0);
        EditText price=field(flex(fields,column(),1,0),"Selling price · SGD",id>0?Receipt.money(p.optLong("price")):"",DECIMAL);
        long mills=p.optLong("costMills");
        String initial=p.has("costMills")?java.math.BigDecimal.valueOf(mills,3).setScale(mills%10==0?2:3).toPlainString():"";
        EditText cost=field(flex(fields,column(),1,12),"Cost price · SGD",initial,DECIMAL);
        cost.setHint(one?"Optional · per unit":"Optional");
        LinearLayout categoryBox=body;
        add(categoryBox,hint("Category · optional, defaults to General"),14);
        AutoCompleteTextView group=add(categoryBox,new AutoCompleteTextView(a),5);
        group.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_dropdown_item_1line,till.categories()));
        group.setThreshold(1);group.setText(p.optString("category"),false);
        group.setSingleLine(true);group.setTextSize(16);group.setTextColor(INK);
        group.setMinHeight(dp(48));group.setBackground(box(WHITE,LINE,10));pad(group,10,6);
        EditText aliases=input("Optional","",TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        if(!loose){
            add(body,hint("Barcodes · optional, one per line"),14);
            aliases.setSingleLine(false);aliases.setMinLines(2);aliases.setMaxLines(5);
            aliases.setSelectAllOnFocus(false);
            JSONArray codes=p.optJSONArray("codes");
            StringBuilder value=new StringBuilder(code);
            if(codes!=null)for(int i=0;i<codes.length();i++){
                if(i>0)value.append('\n');
                value.append(codes.optString(i));
            }
            aliases.setText(value);add(body,aliases,4);
        }
        add(body,hint("Product discount · Applies to future sales. Clear both fields to remove."),12);
        DiscountFields deal=new DiscountFields(body,price,0,p.optLong("deal",-1));
        Runnable save=()->save(id,pack,loose,name,price,cost,group,aliases,deal,false);
        Runnable sale=()->save(id,pack,loose,name,price,cost,group,aliases,deal,true);
        LinearLayout buttons=add(body,row(),16);
        if(loose)flex(buttons,btn("Save only",save),1,0);
        boolean addNow=loose||!code.isEmpty();
        flex(buttons,primary(addNow?"Save and add to bill":"Save product",addNow?sale:save),1.6f,loose?8:0);
    }
    private void save(long id,long pack,boolean loose,EditText name,EditText price,EditText cost,EditText group,EditText aliases,DiscountFields deal,boolean addNow){
        Long mills=Workbook.costMills(val(cost));
        JSONObject args=obj("id",id,"pack",pack,"loose",loose,"name",val(name),"price",cents(val(price)),
            "costMills",mills==null?JSONObject.NULL:mills,"category",val(group),"codes",val(aliases));
        long net=deal.value();
        try{args.put("deal",net<deal.regular()?net:JSONObject.NULL);}catch(JSONException e){throw new IllegalStateException(e);}
        a.action("save",args,result->{
            JSONObject saved=(JSONObject)result;
            if(addNow)till.put(saved);
            else{till.cart.update(saved);close();till.bill();toast("Product saved");}
            till.reload();
        });
    }
}
