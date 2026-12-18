package sg.asiaminimart.pos;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import org.json.*;

class Ui {
    static final int INK=0xff10273b,GREEN=0xff00755b,MINT=0xffe0f7ee,GRAY=0xff546878,
        WHITE=Color.WHITE,LINE=0xffdce4e9,BG=0xfff2f6f8,RED=0xffb12838;
    static final int FULL=-1,FIT=-2;
    final Register a;
    Ui(Register a){this.a=a;}
    int dp(float n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    int width(){return a.getResources().getConfiguration().screenWidthDp;}
    static String money(long n){return CustomerBill.money(n);}
    static String val(EditText e){return e.getText().toString().trim();}
    void toast(String message){Toast.makeText(a,message,Toast.LENGTH_LONG).show();}
    void hideKeyboard(){
        View v=a.getCurrentFocus();
        if(v!=null)((InputMethodManager)a.getSystemService(Activity.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);
    }
    GradientDrawable box(int fill,int border,int radius){
        GradientDrawable b=new GradientDrawable();
        b.setCornerRadius(dp(radius));b.setColor(fill);
        if(border!=0)b.setStroke(dp(1),border);
        return b;
    }
    void clickable(View v,int fill,int border,Runnable r){
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x3324c799),box(fill,border,11),null));
        v.setOnClickListener(b->{
            if(a.busy || (a.till!=null && a.till.scanning()))return;
            try{r.run();}catch(IllegalArgumentException e){toast(e.getMessage());}
        });
        v.setFocusable(true);
    }
    <T extends View> T pad(T v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));return v;}
    LinearLayout column(){
        LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    LinearLayout row(){
        LinearLayout l=new LinearLayout(a);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    <T extends View>T place(LinearLayout parent,T view,int w,int h,float weight,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w,h,weight);
        if(parent.getOrientation()==LinearLayout.VERTICAL)lp.topMargin=dp(gap);
        else lp.leftMargin=dp(gap);
        parent.addView(view,lp);return view;
    }
    <T extends View>T add(LinearLayout parent,T view,int gap){
        return place(parent,view,parent.getOrientation()==LinearLayout.VERTICAL?FULL:FIT,FIT,0,gap);
    }
    <T extends View>T flex(LinearLayout parent,T view,float weight,int gap){
        boolean vert=parent.getOrientation()==LinearLayout.VERTICAL;
        return place(parent,view,vert?FULL:0,vert?0:FIT,weight,gap);
    }
    TextView text(String s,float size,int color,boolean bold){
        TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);t.setIncludeFontPadding(false);return t;
    }
    TextView hint(String s){return text(s,14,GRAY,false);}
    TextView button(String s,int bg,int fg,Runnable r){
        TextView b=text(s,15,fg,true);b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(46));b.setMinWidth(dp(44));clickable(b,bg,bg==WHITE?LINE:0,r);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(v,info);info.setClassName("android.widget.Button");
            }
        });
        return pad(b,12,8);
    }
    TextView btn(String s,Runnable r){return button(s,WHITE,INK,r);}
    TextView primary(String s,Runnable r){return button(s,GREEN,WHITE,r);}
    TextView danger(String s,Runnable r){return button(s,0xfffff1f1,RED,r);}
    EditText input(String placeholder,String initial,int type){
        EditText e=new EditText(a);e.setTextSize(17);e.setTextColor(INK);e.setHintTextColor(GRAY);
        e.setSingleLine(true);e.setInputType(type);e.setBackground(box(WHITE,0xffbdccd5,10));
        e.setMinHeight(dp(48));pad(e,13,8);e.setHint(placeholder);e.setText(initial);
        e.setSelectAllOnFocus(true);e.setSaveEnabled(false);
        return e;
    }
    static final int TEXT=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
    static final int DECIMAL=InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL;
    EditText field(LinearLayout p,String title,String initial,int type){
        add(p,hint(title),14);return add(p,input(title,initial,type),5);
    }
    final class DiscountFields {
        final EditText amount,percent;
        final EditText selling;
        final long base;
        DiscountFields(LinearLayout body,EditText selling,long base,long current){
            this.selling=selling;this.base=base;
            LinearLayout inputs=add(body,row(),0);
            amount=field(flex(inputs,column(),1,0),"Final price · S$",current>=0?Receipt.money(current):"",DECIMAL);
            percent=field(flex(inputs,column(),1,10),"Or discount · %","",DECIMAL);
            TextView preview=add(body,text("",15,GREEN,true),8);
            Runnable show=()->{
                try{
                    long regular=regular(),net=value();
                    String rate=String.format(java.util.Locale.US,"%.2f",regular==0?0:100.0*(regular-net)/regular).replaceFirst("\\.00$","");
                    preview.setText("Charge "+money(net)+"   ·   Save "+money(regular-net)+" ("+rate+"%)");
                }catch(RuntimeException ex){preview.setText(ex.getMessage());}
            };
            watch(amount,()->{if(!val(amount).isEmpty()&&!val(percent).isEmpty())percent.setText("");show.run();});
            watch(percent,()->{if(!val(percent).isEmpty()&&!val(amount).isEmpty())amount.setText("");show.run();});
            if(selling!=null)watch(selling,show);
            show.run();
        }
        long regular(){return selling==null?base:Basket.cents(val(selling));}
        long value(){
            if(val(amount).isEmpty()&&val(percent).isEmpty())return regular();
            return Basket.charge(regular(),val(amount),val(percent));
        }
    }
    void watch(EditText e,Runnable r){
        e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int n,int c){}
            public void onTextChanged(CharSequence s,int i,int n,int c){}
            public void afterTextChanged(Editable s){r.run();}
        });
    }
    Spinner choices(LinearLayout parent,String title,List<String> labels,int selected){
        add(parent,hint(title),14);
        Spinner spin=new Spinner(a,Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> data=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,labels);
        data.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spin.setAdapter(data);spin.setSelection(Math.max(0,selected));
        spin.setMinimumHeight(dp(48));return add(parent,spin,3);
    }
    ImageView brand(){
        ImageView img=new ImageView(a);img.setImageDrawable(a.getApplicationInfo().loadIcon(a.getPackageManager()));
        img.setContentDescription("Asia Minimart");return img;
    }
    void close(){a.closePanel();}
    LinearLayout panel(String title,int max){
        hideKeyboard();close();
        Dialog d=new Dialog(a,android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        a.panel=d;
        LinearLayout shell=pad(column(),20,16);
        shell.setBackground(box(WHITE,0,18));
        LinearLayout header=add(shell,row(),0);
        flex(header,text(title,22,INK,true),1,0);
        TextView x=add(header,btn("×",this::close),10);x.setTextSize(22);x.setContentDescription("Close");
        ScrollView scroll=new ScrollView(a);
        LinearLayout body=pad(column(),1,6);
        scroll.addView(body,new ScrollView.LayoutParams(FULL,FIT));
        place(shell,scroll,FULL,FIT,1,8);
        d.setContentView(shell);
        Window window=d.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.setOnDismissListener(ignored->{if(a.panel==d)a.panelDismissed();});
        d.setCanceledOnTouchOutside(false);
        d.show();
        window.setLayout(Math.min(dp(max),a.getResources().getDisplayMetrics().widthPixels-dp(28)),FIT);
        return body;
    }
    void metric(LinearLayout row,String name,String value){
        LinearLayout p=flex(row,column(),1,3);
        add(p,hint(name),0);add(p,text(value,19,GREEN,true),4);
    }
    LinearLayout block(LinearLayout parent){
        LinearLayout line=add(parent,pad(row(),14,14),10);
        line.setBackground(box(MINT,0,12));return line;
    }
    LinearLayout pair(LinearLayout parent,String label,String amount){
        LinearLayout line=add(parent,row(),10);
        flex(line,text(label,16,INK,false),1,0);
        add(line,text(amount,17,INK,true),8);return line;
    }
    void list(LinearLayout parent,JSONArray data,int max,Row renderer){
        for(int i=0;i<Math.min(data.length(),max);i++)renderer.render(data.optJSONObject(i));
    }
    interface Row{void render(JSONObject item);}
}
