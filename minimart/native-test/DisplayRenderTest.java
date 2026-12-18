package sg.asiaminimart.pos;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.graphics.*;
import java.io.*;
import static sg.asiaminimart.pos.Basket.obj;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,manifest=Config.NONE,qualifiers="w1024dp-h600dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DisplayRenderTest {
    static final String art="minimart/ui/AsiaShop.webp";
    @Test public void packArtwork() throws Exception {
        Bitmap raw=BitmapFactory.decodeFile("minimart/ui/AsiaShop.png");
        Bitmap image=Bitmap.createScaledBitmap(raw,720,720,true);
        try(OutputStream out=new FileOutputStream(art)){
            Assert.assertTrue(image.compress(Bitmap.CompressFormat.WEBP_LOSSY,90,out));
        }
        Assert.assertTrue(BitmapFactory.decodeFile(art).hasAlpha());
    }
    private static CustomerBill order(int n,String method,boolean paid)throws Exception {
        org.json.JSONArray items=new org.json.JSONArray();
        String[] names={"Fresh Eggs 10pc","Oreo Mini Choc","Kampong Eggs 4 pcs","Pork and Beans Hunts","Super Ring 60g","Thumbs Groundnut 1pc"};
        long[] price={350,50,180,150,160,70};
        for(int i=0;i<n;i++)items.put(obj("name",names[i],"price",price[i],"qty",i==1?3:1,"loose",i==1));
        return new CustomerBill(obj("items",items,"paid",paid,"method",method,"tender",2000));
    }
    private void save(CustomerBoard board,String name,long age,int width,int height,long wall)throws Exception{
        Bitmap frame=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        board.drawScene(new Canvas(frame),age,wall);
        try(OutputStream stream=new FileOutputStream(name)){
            frame.compress(Bitmap.CompressFormat.PNG,100,stream);
        }
        frame.recycle();
    }
    @Test public void customerPreview()throws Exception{
        packArtwork();
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=4;
        Bitmap logo=BitmapFactory.decodeFile("minimart/ui/AsiaMinimart.png",options);
        CustomerBoard board=new CustomerBoard(RuntimeEnvironment.getApplication(),logo,BitmapFactory.decodeFile(art));
        java.util.Calendar cal=java.util.Calendar.getInstance();cal.set(2026,11,12,9,25,0);
        long wall=cal.getTimeInMillis();
        new File("minimart/preview").mkdirs();
        board.show(null,false);
        save(board,"minimart/preview/Welcome.png",1200,1024,600,wall);
        save(board,".build/afternoon.png",1200,800,600,wall+5*3600000);
        board.show(order(5,"",false),false);
        save(board,"minimart/preview/Checkout.png",1200,1024,600,wall);
        board.show(order(5,"Cash",true),false);
        save(board,"minimart/preview/ThankYou.png",1200,1024,600,wall);
        board.show(order(6,"Gmart (Paywave)",false),false);
        save(board,".build/long-order.png",1200,800,600,wall);
        if(!Boolean.getBoolean("demo"))return;
        new File(".build/customer-frames").mkdirs();
        for(int i=0;i<108;i++){
            int start=0;
            if(i<32) board.show(null,false);
            else if(i<72){
                int n=(i-32)/8+1;
                start=32+(n-1)*8;
                board.show(order(n,"",false),false);
            }else if(i<84){start=72;board.show(order(5,"Cash",false),false);}
            else {start=84;board.show(order(5,"Cash",true),false);}
            save(board,".build/customer-frames/"+i+".png",(i-start)*100,768,450,wall);
        }
    }
}
