package sg.asiaminimart.pos;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static sg.asiaminimart.pos.Basket.obj;
import static sg.asiaminimart.pos.Ui.*;

public class Register extends Activity {
    CustomerDisplay customer;
    private Hardware hardware;
    private Notifications notifications;
    private Store store;
    private TelegramReports reports;
    private final ExecutorService jobs=Executors.newSingleThreadExecutor();
    private boolean unlocked,picking;
    private File pending;
    private int generation;
    boolean busy;
    private boolean committing;
    Dialog panel;
    Runnable onClose;
    private Ui ui;
    Till till;
    private EditText pin;
    private final Basket cart=new Basket();

    public void onCreate(Bundle state){
        setTheme(android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        store=new Store(this);
        hardware=new Hardware(this);
        customer=new CustomerDisplay(this);
        notifications=new Notifications(this);
        reports=new TelegramReports(this,notifications,jobs,store,TelegramReports::request);
        ui=new Ui(this);
        lock();
    }
    void lock(){
        generation++;
        unlocked=false;
        busy=false;
        closePanel();
        customer.update(null);
        if(till!=null)till.cancelSearch();
        till=null;
        jobs.execute(this::discard);
        LinearLayout page=ui.column();page.setGravity(Gravity.CENTER);
        page.setBackgroundColor(INK);
        ScrollView scroll=new ScrollView(this);
        LinearLayout card=ui.pad(ui.column(),24,20);
        card.setBackground(ui.box(WHITE,0,22));
        boolean shortScreen=getResources().getConfiguration().screenHeightDp<620;
        int logo=ui.dp(shortScreen?64:98);
        ui.place(card,ui.brand(),FULL,logo,0,0);
        TextView title=ui.add(card,ui.hint("Enter your PIN to open the register"),12);
        title.setGravity(Gravity.CENTER);
        pin=ui.add(card,ui.input("PIN","",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD),8);
        pin.setGravity(Gravity.CENTER);pin.setLetterSpacing(.35f);pin.setTextSize(24);
        pin.setShowSoftInputOnFocus(false);
        pin.setCursorVisible(false);
        pin.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        pin.setOnEditorActionListener((v,i,e)->{unlock();return true;});
        for(String[] keys:new String[][]{{"1","2","3"},{"4","5","6"},{"7","8","9"},{"Clear","0","⌫"}}){
            LinearLayout row=ui.add(card,ui.row(),8);
            for(String k:keys){
                TextView b=ui.flex(row,ui.btn(k,()->{
                    String s=val(pin);
                    if(k.equals("Clear"))pin.setText("");
                    else if(k.equals("⌫"))pin.setText(s.substring(0,Math.max(0,s.length()-1)));
                    else pin.append(k);
                }),1,row.getChildCount()==0?0:8);
                b.setTextSize(19);
            }
        }
        ui.add(card,ui.primary("Unlock register",this::unlock),12);
        scroll.addView(card);
        ui.place(page,scroll,Math.min(ui.dp(382),getResources().getDisplayMetrics().widthPixels-ui.dp(24)),FIT,0,0);
        setContentView(page);
        pin.requestFocus();
    }
    private void unlock(){
        if(unlocked)return;
        if(committing){ui.toast("Finishing the previous sale…");return;}
        if(!"2580".equals(val(pin))){pin.setText("");ui.toast("Incorrect PIN");return;}
        pin.setText("");
        unlocked=true;
        till=new Till(this,cart);
        till.open();
    }
    void panelDismissed(){
        panel=null;
        Runnable r=onClose;onClose=null;
        if(r!=null)r.run();
    }
    void closePanel(){
        if(panel!=null){
            Dialog old=panel;panelDismissed();old.dismiss();
        }
    }
    public void onBackPressed(){
        if(busy)return;
        if(panel!=null)closePanel();
        else if(unlocked)lock();
        else moveTaskToBack(true);
    }
    public boolean dispatchKeyEvent(KeyEvent e){
        if(e.getAction()==KeyEvent.ACTION_DOWN && e.getKeyCode()!=KeyEvent.KEYCODE_BACK){
            if(!unlocked && (e.getKeyCode()==KeyEvent.KEYCODE_ENTER || e.getKeyCode()==KeyEvent.KEYCODE_NUMPAD_ENTER)){
                unlock();return true;
            }
            if(unlocked&&panel==null&&till!=null&&till.key(e))return true;
        }
        return super.dispatchKeyEvent(e);
    }
    protected void onStart(){super.onStart();customer.start();reports.start();}
    protected void onStop(){
        reports.stop();
        customer.stop();
        if(unlocked&&!picking)lock();
        super.onStop();
    }
    protected void onDestroy(){
        reports.close();
        generation++;unlocked=false;
        closePanel();
        jobs.execute(()->{discard();store.db.close();});
        jobs.shutdown();
        super.onDestroy();
    }
    interface Done {void accept(Object result) throws Exception;}
    interface Task {Object execute() throws Exception;}
    void read(String op,JSONObject args,Done done){work(false,()->perform(op,args),done);}
    void scan(String code,Runnable finished,Done done){
        work(false,()->perform("scan",obj("code",code)),done,false,finished);
    }
    void action(String op,JSONObject args,Done done){work(true,()->perform(op,args),done);}
    void commit(JSONObject args,Done done){
        if(!unlocked||busy||committing)return;
        committing=true;
        work(true,()->perform("checkout",args),done,true,null);
    }
    void work(boolean exclusive,Task task,Done done){
        work(exclusive,task,done,false,null);
    }
    private void work(boolean exclusive,Task task,Done done,boolean payment,Runnable finished){
        if(!unlocked || (exclusive && busy))return;
        int request=generation;
        if(exclusive){
            busy=true;
            if(panel!=null)panel.setCancelable(false);
        }
        jobs.execute(()->{
            Object value=null;Exception failure=null;
            try{value=task.execute();}catch(Exception e){failure=e;}
            final Exception error=failure;
            final Object result=value;
            runOnUiThread(()->{
                if(payment){
                    committing=false;
                    if(error==null && generation!=request)cart.clear();
                }
                if(isDestroyed()||generation!=request||!unlocked)return;
                if(finished!=null)finished.run();
                if(exclusive){
                    busy=false;
                    if(panel!=null)panel.setCancelable(true);
                }
                try{
                    if(error!=null)throw error;
                    done.accept(result);
                }catch(Exception e){ui.toast(e.getMessage()==null?"Operation failed":e.getMessage());}
            });
        });
    }
    void choose(boolean export){
        chooseFile(export?2:1);
    }
    void chooseFile(int request){
        boolean export=request==2;
        if(busy)return;
        try{
            picking=true;
            Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
              .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY,true)
              .setType(export?"application/octet-stream":"*/*");
            if(export)intent.putExtra(Intent.EXTRA_TITLE,"AsiaMinimart-"+Store.now().replace(':','-')+".db");
            startActivityForResult(intent,request);
        }catch(Exception e){picking=false;ui.toast("Cannot open local file picker");}
    }
    Object perform(String op,JSONObject a) throws Exception {
        switch(op){
            case "import":try{return load(true,a.optBoolean("costOnly"));}finally{discard();}
            case "settings":
                StatFs space=new StatFs(getFilesDir().getPath());
                return hardware.info().put("notifications",notifications.info()).put("total",space.getTotalBytes()).put("available",space.getAvailableBytes())
                  .put("database",getDatabasePath("register.db").length());
            case "setup":hardware.setup(a);return true;
            case "notify":notifications.save(a);return true;
            case "saveWebhook":notifications.saveWebhook(a);return true;
            case "test":hardware.send(new JSONObject().put("id",0).put("stamp",Store.now()).put("method","TEST ONLY").put("items",new JSONArray()).put("total",0).put("tender",0).put("refunded",0));return true;
            case "drawer":hardware.send(null);return true;
            case "print":hardware.send(store.detail(a.getString("id")));return true;
            case "printHandover":hardware.printJob(sink->Receipt.handover(a,store,sink));return true;
            case "void":case "refund":case "checkout":
                JSONObject sale=(JSONObject)store.run(op,a);
                try{notifications.event(op,sale,a,store);}catch(Exception ignored){}
                if(op.equals("checkout") && sale.getString("method").equals("Cash") && getSharedPreferences("hardware",0).getInt("drawer",2)>=0){
                    try{hardware.send(null);}catch(Exception e){sale.put("warning","Drawer • "+e.getMessage());}
                }
                return sale;
            default:return store.run(op,a);
        }
    }
    void discard(){if(pending!=null){pending.delete();pending=null;}}

    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        picking=false;
        if(!unlocked||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(request==2){
            work(true,()->{
                Store.check(!store.db.isWriteAheadLoggingEnabled(),"Export unavailable while WAL is enabled");
                try(InputStream in=new FileInputStream(getDatabasePath("register.db"));
                    OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    byte[] buf=new byte[16384];int n;
                    while((n=in.read(buf))!=-1)out.write(buf,0,n);
                }
                return true;
            },ok->ui.toast("SQLite backup saved locally"));
        }else if(request==1 || request==3){
            boolean sales=request==3;
            ui.toast(sales?"Checking sales…":"Checking products…");
            work(true,()->{
                discard();
                try{
                    pending=File.createTempFile(sales?"history":"catalog",sales?".xls":".xlsx",getCacheDir());
                    try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(pending)){
                        byte[] buf=new byte[16384];int size=0,n;
                        while((n=in.read(buf))!=-1){
                            size+=n;Store.check(size<=20*1024*1024,"Workbook exceeds 20 MB");
                            out.write(buf,0,n);
                        }
                    }
                    return sales?new History(store).load(pending,false):load(false,false);
                }catch(Exception e){discard();throw e;}
            },value->{
                JSONObject preview=(JSONObject)value;
                if(sales){
                    new HistoryScreen(this).preview(preview,()->jobs.execute(this::discard));
                    return;
                }
                LinearLayout body=ui.panel("Import products",500);
                ui.add(body,ui.text(preview.optLong("added")+" new · "+preview.optLong("updated")+" updates",21,GREEN,true),6);
                ui.add(body,ui.hint("Full import updates names, categories, selling prices and supplied costs. Blank costs keep existing values. Other barcodes are kept. Stock is ignored."),12);
                onClose=()->jobs.execute(this::discard);
                ui.add(body,ui.primary("Confirm import",()->importProducts(false)),18);
                if(preview.optLong("matchedCosts")>0){
                    ui.add(body,ui.hint("Keep your current selling prices and only update costs on matching products."),16);
                    ui.add(body,ui.btn("Update costs only · "+preview.optLong("matchedCosts"),()->importProducts(true)),8);
                }
            });
        }
    }
    void importProducts(boolean costOnly){
        ui.toast("Importing…");
        action("import",obj("costOnly",costOnly),done->{
            closePanel();till.reset();
            ui.toast(costOnly?((JSONObject)done).optLong("matchedCosts")+" cost prices updated":"Products imported");
        });
    }
    void history(String month,Done done){
        work(true,()->new History(store).report(month),done);
    }
    void saveHistory(){
        ui.toast("Saving sales…");
        work(true,()->new History(store).load(pending,true),result->{
            closePanel();
            ui.toast(((JSONObject)result).optInt("added")+" sales history lines saved");
            new HistoryScreen(this).open("");
        });
    }
    JSONObject load(boolean commit,boolean costOnly) throws Exception {
        Store.check(pending!=null,"Choose a workbook");
        store.db.beginTransaction();
        try{
            long before=store.number("SELECT count(*) FROM product");
            long previousMax=store.number("SELECT coalesce(max(id),0) FROM product");
            int[] matchedCosts={0};
            Set<Long> seen=new HashSet<>();
            int count=new Workbook((name,category,barcode,price,cost)->{
                Set<String> codes=Store.codes(barcode);
                Store.check(!codes.isEmpty(),"Missing barcode");
                long id=0;
                if(costOnly){
                    if(cost==null)return;
                    for(String c:codes){
                        long match=store.owner(c);
                        if(match==0)continue;
                        Store.check(id==0||id==match,"Barcodes belong to different products");
                        id=match;
                    }
                    if(id==0)return;
                }else id=store.save(0,name,category,price,codes,true);
                Store.check(seen.add(id),"Repeated product "+barcode);
                if(cost!=null){
                    store.setCost(id,cost);
                    if(id<=previousMax)matchedCosts[0]++;
                }
            }).read(pending);
            long added=store.number("SELECT count(*) FROM product")-before;
            if(commit)store.db.setTransactionSuccessful();
            return new JSONObject().put("added",added).put("updated",costOnly?matchedCosts[0]:count-added).put("matchedCosts",matchedCosts[0]);
        }finally{store.db.endTransaction();}
    }
}
