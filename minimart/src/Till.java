package sg.asiaminimart.pos;

import android.app.*;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import org.json.*;
import static sg.asiaminimart.pos.Basket.*;

final class Till extends Ui {
    final Basket cart;
    private EditText query;
    private LinearLayout filters,summary;
    private GridView grid;
    private ListView lines;
    private TextView total,count,pay,other,empty,billDeal;
    private JSONArray groups=new JSONArray(),products=new JSONArray();
    private String category="";
    private boolean loose;
    private int page,version;
    private int scansInFlight;
    private final Runnable delayed=this::refresh;
    private final StringBuilder buffer=new StringBuilder();
    private long lastKey;
    private final SaleScreens sales;
    private final Products catalog;
    private final SettingsPage settings;
    Till(Register a,Basket cart){
        super(a);this.cart=cart;
        sales=new SaleScreens(a,this);catalog=new Products(a,this);settings=new SettingsPage(a);
    }
    void open(){
        LinearLayout root=column();root.setBackgroundColor(BG);
        LinearLayout bar=add(root,pad(row(),14,7),0);
        bar.setBackgroundColor(INK);
        place(bar,brand(),dp(48),dp(48),0,0);
        boolean narrow=width()<730;
        if(!narrow)flex(bar,text("Asia Minimart",19,WHITE,true),1,8);
        add(bar,button("Register",0xff284760,WHITE,this::reset),6);
        add(bar,button("Sales",INK,WHITE,sales::today),4);
        add(bar,button("Settings",INK,WHITE,settings::open),4);
        TextClock clock=new TextClock(a);
        clock.setFormat12Hour("EEE, d MMM   h:mm a");clock.setFormat24Hour("EEE, d MMM   HH:mm");
        clock.setTextSize(14);clock.setTextColor(0xffccdfed);clock.setGravity(Gravity.CENTER);
        if(width()>=870)flex(bar,clock,1,4);
        add(bar,button("Lock",0xff284760,WHITE,a::lock),8);
        LinearLayout panels=flex(root,narrow?column():row(),1,0);
        LinearLayout left=pad(column(),width()>=1000?17:10,10);
        LinearLayout right=pad(column(),width()>=1000?18:10,10);
        right.setBackgroundColor(WHITE);
        if(narrow){flex(panels,left,1,0);flex(panels,right,1,0);}
        else{
            place(panels,left,0,FULL,width()>=1000?61:54,0);
            place(panels,right,0,FULL,width()>=1000?39:46,0);
        }
        LinearLayout search=add(left,row(),0);
        query=flex(search,input("Scan barcode or search products","",TEXT),1,0);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((v,id,e)->{
            if(e==null){hideKeyboard();refresh();}
            return true;
        });
        watch(query,()->{
            page=0;
            if(!category.isEmpty()){category="";chips();}
            cancelSearch();query.postDelayed(delayed,140);
        });
        add(search,btn("×",()->query.setText("")),5).setContentDescription("Clear search");
        TextView newItem=add(search,btn("+ Product",()->catalog.create("",loose,0)),6);
        newItem.setTag("newItem");
        HorizontalScrollView scroll=new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);filters=row();scroll.addView(filters);
        add(left,scroll,9);
        summary=add(left,row(),4);
        grid=new GridView(a);
        grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(158));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(9));grid.setVerticalSpacing(dp(9));
        grid.setAdapter(cards);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        empty=text("",16,GRAY,false);empty.setGravity(Gravity.CENTER);
        FrameLayout area=flex(left,new FrameLayout(a),1,5);
        area.addView(grid);area.addView(empty);grid.setEmptyView(empty);
        LinearLayout heading=add(right,row(),0);
        flex(heading,text("Current bill",22,INK,true),1,0);
        count=add(heading,pad(text("0",15,GREEN,true),12,5),4);
        count.setBackground(box(MINT,0,20));
        add(heading,button("Clear",WHITE,RED,this::confirmClear),10);
        lines=flex(right,new ListView(a),1,6);
        lines.setAdapter(tickets);lines.setDividerHeight(dp(1));
        TextView prompt=text("Ready for a sale\n\nScan a barcode or tap a product",17,GRAY,false);
        prompt.setGravity(Gravity.CENTER);flex(right,prompt,1,0);lines.setEmptyView(prompt);
        LinearLayout totals=add(right,row(),6);
        flex(totals,text("Total",16,INK,true),1,0);
        billDeal=add(totals,button("Bill discount",MINT,GREEN,()->discount(null,null)),0);
        billDeal.setTextSize(13);
        total=add(totals,text("",32,INK,true),3);
        LinearLayout payments=add(right,row(),10);
        pay=place(payments,primary("Cash",()->sales.payment("Cash")),0,dp(65),1.65f,0);
        pay.setTextSize(25);
        other=place(payments,btn("Other payments",sales::methods),0,dp(65),1,9);
        root.setFocusableInTouchMode(true);
        a.setContentView(root);root.requestFocus();
        reload();bill();
    }
    void cancelSearch(){version++;if(query!=null)query.removeCallbacks(delayed);}
    String selectedCategory(){return category;}
    List<String> categories(){
        List<String> names=new ArrayList<>();
        for(int i=0;i<groups.length();i++)names.add(groups.optJSONObject(i).optString("category"));
        return names;
    }
    void reset(){
        category="";loose=false;page=0;query.setText("");reload();
    }
    void reload(){
        a.read("categories",obj(),data->{groups=(JSONArray)data;chips();refresh();});
    }
    private void choose(String cat,boolean single){
        category=cat;loose=single;page=0;chips();refresh();
    }
    private void chip(String title,String cat,boolean single){
        boolean active=loose==single && category.equals(cat);
        TextView v=add(filters,button(title,active?GREEN:WHITE,active?WHITE:INK,()->choose(cat,single)),filters.getChildCount()==0?0:7);
        v.setMinHeight(dp(42));v.setTextSize(14);
    }
    private void chips(){
        filters.removeAllViews();chip("All items","",false);chip("Loose items","",true);
        for(int i=0;i<groups.length();i++){
            String cat=groups.optJSONObject(i).optString("category");
            chip(cat,cat,false);
        }
        TextView button=a.getWindow().getDecorView().findViewWithTag("newItem");
        if(button!=null)button.setText(loose?"+ Loose item":"+ Product");
    }
    void refresh(){
        cancelSearch();
        int request=version;
        a.read("search",obj("q",val(query),"category",category,"looseOnly",loose,"offset",page*48),data->{
            if(request!=version)return;
            products=(JSONArray)data;
            summary.removeAllViews();
            int n=0;
            for(int i=0;i<groups.length();i++){
                JSONObject g=groups.optJSONObject(i);
                if(category.isEmpty()||category.equals(g.optString("category")))n+=g.optInt("n");
            }
            String label=loose?"Loose items":val(query).isEmpty()?n+(n==1?" product":" products"):"Search results";
            flex(summary,text(label,15,INK,true),1,0);
            if(page>0)add(summary,btn("‹",()->{page--;refresh();}),4).setContentDescription("Previous products");
            if(page>0||products.length()>48)add(summary,hint(""+(page+1)),6);
            if(products.length()>48)add(summary,btn("›",()->{page++;refresh();}),5).setContentDescription("Next products");
            add(summary,button("Import Excel",BG,GREEN,()->{
                if(cart.size()>0){toast("Complete or clear the bill before importing");return;}
                a.choose(false);
            }),4);
            empty.setText(groups.length()==0?"Choose Import Excel or add a product":loose?"No loose items found\nTap + Loose item or open ••• on a pack":"No matches. Try another name or barcode.");
            cards.notifyDataSetChanged();grid.setSelection(0);
        });
    }
    final class Card extends LinearLayout {
        final TextView kind,name,price,edit;
        Card(){
            super(a);setOrientation(VERTICAL);setLayoutParams(new AbsListView.LayoutParams(FULL,dp(150)));
            LinearLayout top=add(this,row(),0);
            kind=flex(top,text("",11,GREEN,true),1,10);kind.setSingleLine();kind.setEllipsize(TextUtils.TruncateAt.END);
            edit=add(top,button("•••",0,GRAY,()->catalog.edit((long)getTag())),0);
            edit.setContentDescription("Edit product");
            name=flex(this,text("",16,INK,true),1,0);pad(name,11,0);
            name.setMaxLines(3);name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout bottom=add(this,pad(row(),10,8),0);
            price=flex(bottom,text("",19,GREEN,true),1,0);
            TextView plus=add(bottom,pad(text("+",20,GREEN,true),9,2),2);
            plus.setBackground(box(MINT,0,8));
        }
        void bind(JSONObject p){
            setTag(p.optLong("id"));
            boolean one=single(p);
            kind.setText(one?"LOOSE · 1 UNIT":p.optString("category").toUpperCase(Locale.ROOT));
            kind.setTextColor(one?0xff92550d:GREEN);name.setText(p.optString("name"));
            price.setText(money(p.optLong("deal",p.optLong("price"))));
            clickable(this,one?0xfffffaef:WHITE,one?0xffe9c489:LINE,()->put(p));
        }
    }
    private final BaseAdapter cards=new BaseAdapter(){
        public int getCount(){return Math.min(48,products.length());}
        public JSONObject getItem(int pos){return products.optJSONObject(pos);}
        public long getItemId(int pos){return getItem(pos).optLong("id");}
        public View getView(int pos,View old,ViewGroup parent){
            Card c=old==null?new Card():(Card)old;c.bind(getItem(pos));return c;
        }
    };
    private final BaseAdapter tickets=new BaseAdapter(){
        public int getCount(){return cart.size();}
        public JSONObject getItem(int pos){return cart.get(pos);}
        public long getItemId(int pos){return getItem(pos).optLong("id");}
        public View getView(int pos,View old,ViewGroup parent){
            JSONObject p=getItem(pos);long id=p.optLong("id");
            int qty=p.optInt("qty");long price=p.optLong("price");
            LinearLayout line=pad(column(),0,9);
            LinearLayout first=add(line,row(),0);
            flex(first,text(label(p),16,INK,true),1,0);
            TextView deal=add(first,button("Item discount",MINT,GREEN,()->
                a.action("product",obj("id",id),v->discount(p,(JSONObject)v))),0);
            pad(deal,6,4).setTextSize(12);
            long regular=p.optLong("list",price);
            boolean reduced=price<regular;
            add(first,text(money(qty*price),17,reduced?GREEN:INK,true),8);
            if(reduced){
                LinearLayout summary=add(line,row(),2);
                TextView original=add(summary,text(money(regular),14,GRAY,false),0);
                original.setPaintFlags(original.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
                add(summary,text(money(price)+" each",15,GREEN,true),7);
                String rate=String.format(Locale.US,"%.2f",100.0*(regular-price)/regular)
                    .replaceFirst("\\.?0+$","");
                String savings=rate+"% OFF · Saved "+money((regular-price)*qty);
                TextView badge=add(summary,pad(text(savings,13,GREEN,true),8,4),10);
                badge.setBackground(box(MINT,0,8));
            }
            LinearLayout ops=add(line,row(),3);
            flex(ops,reduced?new View(a):hint(money(price)+" each"),1,0);
            add(ops,button("−",BG,INK,()->adjust(id,-1)),3).setTextSize(21);
            add(ops,btn(""+qty,()->quantity(id)),3);
            add(ops,button("+",BG,INK,()->adjust(id,1)),3).setTextSize(21);
            add(ops,danger("Remove",()->{cart.quantity(id,0);bill();}),7);
            return line;
        }
    };
    private void discount(JSONObject item,JSONObject product){
        boolean all=item==null;
        Store.check(cart.size()>0,"Add an item first");
        long base=all?cart.subtotal():item.optLong("base");
        Store.check(base<=99999999,"Check bill total");
        long current=all?cart.total():item.optLong("price");
        LinearLayout body=panel(all?"Bill discount":"Item discount",470);
        if(all)add(body,hint("Subtotal "+money(base)+" · Changing items clears this bill discount."),6);
        else{
            add(body,text(label(item),17,INK,true),6);
            String cost=product.isNull("costMills")?"Not set":"S$"+java.math.BigDecimal.valueOf(product.optLong("costMills"),3).toPlainString();
            add(body,hint("Unit price "+money(base)+"   ·   Cost "+cost),6);
            add(body,hint("Applies to all "+item.optInt("qty")+" units on this bill only."),4);
        }
        DiscountFields fields=new DiscountFields(body,null,base,current<base?current:-1);
        LinearLayout actions=add(body,row(),14);
        if(current<base)flex(actions,btn("Reset price",()->{cart.discount(item,base);close();bill();}),1,0);
        flex(actions,primary("Apply discount",()->{cart.discount(item,fields.value());close();bill();}),1,6);
    }
    private void adjust(long id,int delta){
        JSONObject p=cart.find(id);
        if(p!=null){cart.quantity(id,p.optInt("qty")+delta);bill();}
    }
    private void quantity(long id){
        JSONObject p=cart.find(id);if(p==null)return;
        LinearLayout body=panel("Change quantity",410);
        EditText e=field(body,label(p),""+p.optInt("qty"),InputType.TYPE_CLASS_NUMBER);
        add(body,primary("Update bill",()->{
            Store.check(val(e).matches("[0-9]{1,4}"),"Enter 0 to 9999");
            cart.quantity(id,Integer.parseInt(val(e)));close();bill();
        }),14);
        e.requestFocus();e.selectAll();
    }
    private void confirmClear(){
        if(cart.size()==0)return;
        LinearLayout b=panel("Clear this bill?",390);
        add(b,danger("Remove all items",()->{cart.clear();close();bill();}),6);
    }
    void put(JSONObject p){
        cart.add(p);close();hideKeyboard();bill();lines.setSelection(0);
        if(!val(query).isEmpty())query.setText("");
        query.clearFocus();
    }
    void bill(){render();a.customer.update(cart.customer("",false,cart.total()));}
    void render(){
        long n=0;
        for(int i=0;i<cart.size();i++)n+=cart.get(i).optInt("qty");
        count.setText(""+n);total.setText(money(cart.total()));
        long saved=cart.subtotal()-cart.total();
        billDeal.setText(saved==0?"Bill discount":"Bill discount\n−"+money(saved));
        tickets.notifyDataSetChanged();
        for(TextView b:new TextView[]{pay,other}){
            b.setEnabled(n>0);b.setAlpha(n>0?1f:.55f);
        }
    }
    boolean key(KeyEvent e){
        if(e.isCtrlPressed()||e.isAltPressed()||e.isMetaPressed())return false;
        int key=e.getKeyCode();
        if(e.getEventTime()-lastKey>300)buffer.setLength(0);
        lastKey=e.getEventTime();
        if(key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER||key==KeyEvent.KEYCODE_TAB){
            String code=query.hasFocus()?val(query):buffer.toString().trim();
            buffer.setLength(0);
            if(code.isEmpty())return false;
            if(a.busy)return true;
            query.setText("");query.clearFocus();hideKeyboard();
            scansInFlight++;
            a.scan(code,()->scansInFlight--,p->{
                if(a.panel!=null){toast("Finish the current dialog and rescan "+code);return;}
                if(p instanceof JSONObject)put((JSONObject)p);else catalog.missing(code);
            });
            return true;
        }
        if(query.hasFocus()){buffer.setLength(0);return false;}
        int ch=e.getUnicodeChar();
        if(ch>=32 && ch<0x110000){if(buffer.length()<128)buffer.appendCodePoint(ch);return true;}
        return false;
    }
    boolean scanning(){return scansInFlight>0;}
}
