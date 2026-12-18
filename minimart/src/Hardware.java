package sg.asiaminimart.pos;

import android.app.*;
import android.content.*;
import android.hardware.usb.*;
import android.os.Build;
import android.view.InputDevice;
import org.json.*;
import java.io.*;
import java.util.Locale;
import com.imin.printerlib.IminPrintUtils;
import java.net.*;

final class Hardware {
    private final Context context;
    private final UsbManager usb;
    private final SharedPreferences prefs;
    Hardware(Context c){
        context=c;
        usb=(UsbManager)c.getSystemService(Context.USB_SERVICE);
        prefs=c.getSharedPreferences("hardware",0);
    }
    private String key(UsbDevice device){
        return String.format(Locale.US,"%04x:%04x",device.getVendorId(),device.getProductId());
    }
    private UsbEndpoint output(UsbInterface face){
        if(face.getInterfaceClass()!=UsbConstants.USB_CLASS_PRINTER && face.getInterfaceClass()!=255)return null;
        for(int i=0;i<face.getEndpointCount();i++){
            UsbEndpoint ep=face.getEndpoint(i);
            if(ep.getType()==UsbConstants.USB_ENDPOINT_XFER_BULK && ep.getDirection()==UsbConstants.USB_DIR_OUT)return ep;
        }
        return null;
    }
    JSONObject info() throws Exception {
        JSONArray devices=new JSONArray(),inputs=new JSONArray();
        for(UsbDevice d:usb.getDeviceList().values()){
            boolean possible=false;
            for(int i=0;i<d.getInterfaceCount();i++)possible|=output(d.getInterface(i))!=null;
            devices.put(new JSONObject().put("id",key(d)).put("name",d.getProductName()).put("print",possible));
        }
        for(int id:InputDevice.getDeviceIds()){
            InputDevice input=InputDevice.getDevice(id);
            if(input!=null && !input.isVirtual() && input.getKeyboardType()!=0)inputs.put(input.getName());
        }
        return new JSONObject().put("model",Build.MANUFACTURER+" "+Build.MODEL+" • Android "+Build.VERSION.RELEASE)
          .put("usb",devices).put("inputs",inputs).put("printer",prefs.getString("printer","imin")).put("drawer",prefs.getInt("drawer",2));
    }
    void setup(JSONObject a) throws Exception {
        String printer=a.getString("printer");
        prefs.edit().putString("printer",printer).putInt("drawer",a.getInt("drawer")).apply();
        for(UsbDevice d:usb.getDeviceList().values()){
            if(printer.equals(key(d)) && !usb.hasPermission(d)){
                Intent request=new Intent(context.getPackageName()+".USB").setPackage(context.getPackageName());
                usb.requestPermission(d,PendingIntent.getBroadcast(context,0,request,PendingIntent.FLAG_IMMUTABLE));
            }
        }
    }
    void send(JSONObject sale) throws Exception {
        int drawer=prefs.getInt("drawer",2);
        if(sale==null && drawer<0)throw new IOException("Drawer disabled in Settings");
        if(sale==null && drawer==2){
            File control=new File("/sys/class/neostra_gpioctl/dev/gpioctl");
            if(!control.canWrite())throw new IOException("D4 drawer port unavailable. Check iMin Diagnosis.");
            try(OutputStream out=new FileOutputStream(control)){out.write(new byte[]{49,10});}
            return;
        }
        sendRaw(sale==null?new byte[]{27,112,(byte)drawer,50,(byte)200}:Receipt.print(sale));
    }
    void sendRaw(byte[] data) throws Exception {
        printJob(sink->sink.write(data));
    }
    interface Job {void print(Receipt.Sink sink)throws Exception;}
    void printJob(Job job) throws Exception {
        String route=prefs.getString("printer","imin");
        if(route.equals("imin")){
            try{
                IminPrintUtils p=IminPrintUtils.getInstance(context.getApplicationContext());
                p.initPrinter(IminPrintUtils.PrintConnectType.USB);
                int status=p.getPrinterStatus(IminPrintUtils.PrintConnectType.USB);
                if(status!=0)throw new IOException("iMin printer status "+status+" • Check USB access and paper, then retry");
                job.print(bytes->p.sendRAWData(bytes));
            }catch(LinkageError ex){throw new IOException("iMin SDK unavailable. Select USB printer.");}
            return;
        }
        if(route.equals("lan")){
            try(Socket socket=new Socket()){
                socket.connect(new InetSocketAddress("192.168.43.22",9100),2500);
                job.print(socket.getOutputStream()::write);
            }
            return;
        }
        if(route.equals("serial")){
            File serial=new File("/dev/ttySerialPrinter");
            if(!serial.canWrite())throw new IOException("Serial printer unavailable. Try iMin D4 USB.");
            Process config=new ProcessBuilder("/system/bin/stty","-F",serial.getPath(),"9600","raw","-echo").start();
            if(config.waitFor()!=0)throw new IOException("Cannot set serial printer to 9600 baud");
            try(OutputStream out=new FileOutputStream(serial)){job.print(out::write);}
            return;
        }
        for(UsbDevice d:usb.getDeviceList().values()){
            if(!key(d).equals(prefs.getString("printer","")))continue;
            if(!usb.hasPermission(d))throw new IOException("Save printer settings again and allow USB access");
            for(int i=0;i<d.getInterfaceCount();i++){
                UsbInterface face=d.getInterface(i);
                UsbEndpoint ep=output(face);
                if(ep==null)continue;
                UsbDeviceConnection c=usb.openDevice(d);
                if(c==null)throw new IOException("Cannot open printer");
                try{
                    if(!c.claimInterface(face,true))throw new IOException("Printer busy");
                    job.print(data->{
                        for(int at=0;at<data.length;){
                            int sent=c.bulkTransfer(ep,data,at,Math.min(4096,data.length-at),2500);
                            if(sent<=0)throw new IOException("Printer did not accept data");
                            at+=sent;
                        }
                    });
                    c.releaseInterface(face);
                    return;
                }finally{c.close();}
            }
        }
        throw new IOException("Connect and select a USB ESC/POS printer in Settings");
    }
}
