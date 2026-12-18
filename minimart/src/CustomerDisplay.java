package sg.asiaminimart.pos;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.view.*;
import android.text.*;

final class CustomerDisplay implements DisplayManager.DisplayListener {
    private final Activity activity;
    private final DisplayManager manager;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Presentation presentation;
    private CustomerBoard board;
    private boolean active,testing;
    private CustomerBill current;
    private String status="No second screen detected";
    private final Runnable endTest=()->{testing=false;render();};
    private final Runnable clearSale=()->update(null);

    CustomerDisplay(Activity a){
        activity=a;
        manager=(DisplayManager)a.getSystemService(Context.DISPLAY_SERVICE);
    }
    void start(){
        active=true;
        manager.registerDisplayListener(this,handler);
        connect();
    }
    void stop(){
        active=false;
        manager.unregisterDisplayListener(this);
        handler.removeCallbacks(endTest);
        testing=false;
        if(current!=null && current.paid)current=null;
        handler.removeCallbacks(clearSale);
        dismiss();
    }
    private void dismiss(){
        Presentation old=presentation;
        presentation=null;board=null;
        if(old!=null)old.dismiss();
    }
    public void onDisplayAdded(int id){connect();}
    public void onDisplayChanged(int id){connect();}
    public void onDisplayRemoved(int id){connect();}
    String reconnect(){
        dismiss();
        return check(true);
    }
    String diagnostics(){
        StringBuilder info=new StringBuilder();
        for(Display d:manager.getDisplays()){
            if(info.length()>0)info.append("\n");
            Point size=new Point();d.getSize(size);
            info.append("#").append(d.getDisplayId()).append("  ").append(d.getName()).append("  ")
                .append(size.x).append(" × ").append(size.y);
            if(d.getDisplayId()==Display.DEFAULT_DISPLAY)info.append(" · cashier");
            if((d.getFlags()&Display.FLAG_PRIVATE)!=0)info.append(" · private");
            if(d.getState()==Display.STATE_OFF)info.append(" · off");
        }
        if(board!=null)info.append("\n").append(board.frames>0?"Asia Minimart has drawn "+board.frames+" frames.":"Waiting for first frame.");
        return info.toString();
    }

    private void connect(){
        if(!active)return;
        Display chosen=null;
        // Some older POS firmware omits the presentation flag on the rear panel.
        for(String category:new String[]{DisplayManager.DISPLAY_CATEGORY_PRESENTATION,null}){
            for(Display display:manager.getDisplays(category)){
                if(display.getDisplayId()==Display.DEFAULT_DISPLAY || !display.isValid()
                    || (display.getFlags()&Display.FLAG_PRIVATE)!=0)continue;
                if(chosen!=null){
                    dismiss();
                    status="Multiple screens detected. Disconnect extra displays and retry.";
                    return;
                }
                chosen=display;
            }
            if(chosen!=null)break;
        }
        if(chosen==null){dismiss();status="No second screen detected";return;}
        if(presentation!=null && presentation.isShowing() &&
            presentation.getDisplay().getDisplayId()==chosen.getDisplayId())return;
        dismiss();
        try{
            Presentation window=new Presentation(activity,chosen,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
            CustomerBoard content=new CustomerBoard(window.getContext());
            window.setContentView(content);
            window.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.setOnDismissListener(d->{
                if(presentation==window){
                    presentation=null;board=null;
                    status="Customer window closed. Tap Test screen to reconnect.";
                }
            });
            window.show();
            presentation=window;board=content;
            Point size=new Point();chosen.getSize(size);
            status="Connected · "+chosen.getName()+" · "+size.x+" × "+size.y;
            render();
        }catch(RuntimeException e){
            dismiss();
            status="Cannot open "+chosen.getName()+" ("+e.getClass().getSimpleName()+")";
        }
    }
    String check(boolean test){
        connect();
        if(test && board!=null){
            testing=true;
            handler.removeCallbacks(endTest);
            handler.postDelayed(endTest,10000);
            render();
        }
        return status;
    }
    void update(CustomerBill next){
        handler.removeCallbacks(endTest);
        handler.removeCallbacks(clearSale);
        testing=false;
        current=next;
        if(current!=null && current.paid)handler.postDelayed(clearSale,9000);
        render();
    }
    private void render(){
        if(board!=null)board.show(current,testing);
    }

}
