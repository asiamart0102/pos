package sg.asiaminimart.pos;
import android.content.Context;
import java.io.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.json.*;

public class HandoverPreview {
    public static void main(String[] args)throws Exception{
        Store s=new Store(new Context());
        String day="2026-12-11";
        String[] products={"Oreo Mini Choc","Fresh Milk 1L","Pancit Canton","Fresh Milk 1L"};
        int[] price={50,350,120,350},qty={3,2,5,1};
        for(int i=0;i<4;i++){
            JSONArray items=new JSONArray().put(new JSONObject().put("id",i==3?2:i+1).put("name",products[i]).put("price",price[i]).put("qty",qty[i]).put("loose",i==0?1:0)
                .put("category",i==0?"Snacks":i==2?"Instant noodles":"Dairy"));
            s.db.execSQL("INSERT INTO sale(id,stamp,method,total,items) VALUES(?,?,?,?,?)",new Object[]{401+i,day+" "+new String[]{"08:10:24","09:12:03","09:55:42","10:21:00"}[i],Store.METHODS.get(i),price[i]*qty[i],items.toString()});
        }
        s.db.execSQL("UPDATE sale SET voided='2026-12-11 10:22:15',reason='Wrong payment method' WHERE id=404");
        s.db.execSQL("INSERT INTO refund(sale,stamp,amount,reason) VALUES(402,'2026-12-11 10:02:30',350,'One damaged carton')");
        JSONObject snap=s.report(new JSONObject().put("day",day).put("cut","11:59").put("handover",true));
        for(String key:Store.SECTIONS)snap.put(key,true);
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        Receipt.handover(snap,s,buffer::write);
        String[] lines=buffer.toString("US-ASCII").split("\n");
        int width=620,height=96+lines.length*25;
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(227,234,233));g.fillRect(0,0,width,height);
        g.setColor(new Color(208,216,215));g.fillRect(25,21,576,height-34);
        g.setColor(new Color(255,254,250));g.fillRect(22,16,576,height-34);
        g.setColor(new Color(26,29,28));
        boolean bold=false,center=false;
        int size=0,y=41;
        for(String line:lines){
            StringBuilder text=new StringBuilder();
            for(int i=0;i<line.length();i++){
                char c=line.charAt(i);
                if(c==27||c==29){
                    char op=line.charAt(++i);
                    if(op=='@')continue;
                    int n=line.charAt(++i);
                    if(op=='E')bold=n!=0;
                    if(op=='a')center=n==1;
                    if(op=='!')size=n;
                }else text.append(c);
            }
            int sx=1+(size>>4),sy=1+(size&15);
            if(text.length()>42)throw new Exception("Line too long");
            Graphics2D row=(Graphics2D)g.create();
            row.setFont(new Font(Font.MONOSPACED,bold?Font.BOLD:Font.PLAIN,20));
            int w=row.getFontMetrics().stringWidth(text.toString());
            row.translate(center?(width-sx*w)/2:58,y+sy*19);
            row.scale(sx,sy);
            row.drawString(text.toString(),0,0);row.dispose();
            y+=25*sy;
        }
        g.dispose();ImageIO.write(image,"png",new File("minimart/preview/Handover.png"));
    }
}
