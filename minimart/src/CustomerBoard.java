package sg.asiaminimart.pos;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.*;
import android.os.SystemClock;
import android.text.*;
import android.view.View;
import java.util.*;
import java.text.SimpleDateFormat;
import static android.graphics.Paint.Align.*;

// One lightweight drawing surface for the rear panel. No cashier controls or product costs.
final class CustomerBoard extends View {
    private static final int INK=0xff10273b,TEAL=0xff00785e,MINT=0xff43deb0,CREAM=0xfffffcf2,
        GOLD=0xffffb629,GRAY=0xff536776,SOFT=0xffdbf8e9,WHITE=0xffffffff;
    private final TextPaint pen=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    private final Typeface heavy=Typeface.create("sans-serif-black",Typeface.NORMAL);
    private final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private final Bitmap logo,shopfront;
    private final Calendar clock=Calendar.getInstance();
    private final SimpleDateFormat day=new SimpleDateFormat("EEE, d MMM",Locale.ENGLISH);
    private final SimpleDateFormat time=new SimpleDateFormat("h:mm a",Locale.ENGLISH);
    private long minute=-1,started;
    private String greeting="",now="",today="",total="",tender="",change="",count="";
    private CustomerBill bill;
    private boolean testing;
    private int page;
    int frames;
    private final Runnable nextPage=()->{page++;invalidate();};
    private final Runnable animate=this::invalidate;

    static Bitmap image(Context context,String name,int sample){
        Resources res=context.getResources();
        int id=res.getIdentifier(name,"drawable",context.getPackageName());
        if(id==0)return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inScaled=false;opts.inSampleSize=sample;
        return BitmapFactory.decodeResource(res,id,opts);
    }
    CustomerBoard(Context c){this(c,image(c,"logo",4),image(c,"shopfront",1));}
    CustomerBoard(Context c,Bitmap logo,Bitmap shopfront){
        super(c);
        this.logo=logo;this.shopfront=shopfront;
        setBackgroundColor(CREAM);
    }
    void show(CustomerBill data,boolean test){
        cancel();page=0;bill=data;testing=test;started=SystemClock.uptimeMillis();
        if(data!=null){
            total=CustomerBill.money(data.total);
            tender=CustomerBill.money(data.tender);
            change=CustomerBill.money(data.tender-data.total);
            count=data.count+(data.count==1?" item":" items");
        }
        invalidate();
    }
    private void cancel(){removeCallbacks(animate);removeCallbacks(nextPage);}
    protected void onDetachedFromWindow(){cancel();super.onDetachedFromWindow();}
    protected void onDraw(Canvas c){
        super.onDraw(c);
        frames++;
        cancel();
        long age=SystemClock.uptimeMillis()-started;
        drawScene(c,age,System.currentTimeMillis());
        if(testing)postDelayed(animate,1000);
        else if(bill==null || bill.lines.length==0 || bill.paid)postDelayed(animate,85);
        else if(age<340)postDelayed(animate,33);
    }

    private void color(int color){
        pen.setShader(null);pen.setColor(color);pen.setStyle(Paint.Style.FILL);
    }
    private void box(Canvas c,float x,float y,float w,float h,float radius,int tint){
        color(tint);c.drawRoundRect(x,y,x+w,y+h,radius,radius,pen);
    }
    private void picture(Canvas c,Bitmap art,float x,float y,float size){
        if(art==null)return;
        color(WHITE);rect.set(x,y,x+size,y+size);c.drawBitmap(art,null,rect,pen);
    }
    private void label(Canvas c,String s,float x,float y,float size,float max,int tint,Typeface font,Paint.Align side){
        color(tint);pen.setTextAlign(side);pen.setTypeface(font);pen.setTextSize(size);
        pen.setLetterSpacing(font==heavy?-.032f:0);
        float width=pen.measureText(s);
        if(width>max){
            pen.setTextSize(Math.max(size*.72f,size*max/width));
            s=TextUtils.ellipsize(s,pen,max,TextUtils.TruncateAt.END).toString();
        }
        c.drawText(s,x,y-(pen.ascent()+pen.descent())/2,pen);
    }
    private void stroke(Canvas c,float width,int tint){
        color(tint);pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);pen.setStrokeWidth(width);c.drawPath(path,pen);
    }
    private void star(Canvas c,float x,float y,float size,int tint,float phase){
        float r=size*(.79f+.21f*(float)Math.cos(phase)),k=.18f*r;
        path.rewind();path.moveTo(x,y-r);
        path.cubicTo(x+k,y-k,x+k,y-k,x+r,y);
        path.cubicTo(x+k,y+k,x+k,y+k,x,y+r);
        path.cubicTo(x-k,y+k,x-k,y+k,x-r,y);
        path.cubicTo(x-k,y-k,x-k,y-k,x,y-r);
        color(tint);c.drawPath(path,pen);
    }
    private void brand(Canvas c,float x,float y,float size){
        picture(c,logo,x,y,size);
        label(c,"Asia Minimart",x+size+14,y+size/2,26,262,INK,heavy,LEFT);
    }
    private void art(Canvas c,float x,float y,float side,float phase){
        color(0x19035440);
        c.drawOval(x-.43f*side,y+.39f*side,x+.43f*side,y+.51f*side,pen);
        picture(c,shopfront,x-side/2,y-side/2,side);
        if(shopfront==null)return;
        // Follow the parol in the right-hand window at every display size.
        float lampX=x+.306f*side,lampY=y-.043f*side;
        float pulse=.5f+.5f*(float)Math.cos(phase*2);
        for(int i=1;i<=7;i++){
            color(android.graphics.Color.argb((int)(pulse*16),255,232,106));
            c.drawCircle(lampX,lampY,side*.016f*i,pen);
        }
        star(c,lampX,lampY,side*.030f,WHITE,phase*2);
        star(c,x-.47f*side,y-.383f*side,side*.036f,GOLD,phase);
        star(c,x+.438f*side,y-.438f*side,side*.035f,TEAL,phase+2);
    }
    void drawScene(Canvas c,long age,long wallTime){
        if(minute!=wallTime/60000L){
            minute=wallTime/60000L;clock.setTimeInMillis(wallTime);
            int hour=clock.get(Calendar.HOUR_OF_DAY);
            greeting=hour<12?"morning!":hour<18?"afternoon!":"evening!";
            now=time.format(clock.getTime());today=day.format(clock.getTime());
        }
        float scale=Math.min(c.getWidth()/850f,c.getHeight()/600f);
        if(scale<=0)return;
        float w=c.getWidth()/scale,h=c.getHeight()/scale;
        c.save();c.scale(scale,scale);c.drawColor(CREAM);
        if(testing){
            c.drawColor(INK);
            picture(c,logo,w/2-62,h/2-190,124);
            label(c,"Asia Minimart",w/2,h/2-18,48,w*.86f,WHITE,heavy,CENTER);
            long s=Math.max(1,10-age/1000);
            label(c,"Customer screen test   ·   "+s,w/2,h/2+69,36,w*.9f,MINT,medium,CENTER);
            box(c,w*.15f,h/2+130,w*.07f*s,11,5,MINT);
        }else if(bill!=null&&!bill.paid&&bill.lines.length>0){
            order(c,w,h,age);
        }else{
            c.translate(0,(h-600)/2);
            hero(c,w,age,bill!=null&&bill.paid);
        }
        c.restore();
    }
    private void hero(Canvas c,float w,long age,boolean paid){
        float phase=age%4200/4200f*6.283185f;
        float x=w*.062f,right=w*.945f;
        float side=Math.min(485,w*.49f),cx=w*.747f;
        color(0xffd8f7e6);c.drawCircle(w*.863f,321,w*.367f,pen);
        color(0xffb6efd6);c.drawCircle(w*.94f,552,w*.305f,pen);
        art(c,cx,324,side,phase);
        brand(c,x,38,78);
        label(c,today+"   ·   "+now,right,59,21,w*.35f,INK,medium,RIGHT);
        float max=w*.432f;
        if(!paid){
            float first=Math.min(99,w*.103f);
            label(c,"Good",x-4,224,first,max,INK,heavy,LEFT);
            label(c,greeting,x-4,318,first,max,TEAL,heavy,LEFT);
            float end=x+Math.min(max,pen.measureText(greeting));
            path.rewind();path.moveTo(x+2,391);path.quadTo((x+end)*.5f,370,end-10,385);
            stroke(c,8,GOLD);
            label(c,"Welcome to Asia Minimart.",x,456,27,max,INK,medium,LEFT);
            label(c,"Mabuhay, kabayan!",x,500,24,max,TEAL,medium,LEFT);
        }else{
            float progress=Math.min(1,age/480f);
            color(TEAL);c.drawCircle(x+26,185,26,pen);
            path.rewind();path.moveTo(x+14,185);
            if(progress<.38f)path.lineTo(x+14+9*progress/.38f,185+9*progress/.38f);
            else{path.lineTo(x+23,194);path.lineTo(x+23+16*(progress-.38f)/.62f,194-18*(progress-.38f)/.62f);}
            stroke(c,5,WHITE);
            label(c,"Payment complete",x+66,185,24,max-68,TEAL,medium,LEFT);
            label(c,"Thank you!",x-3,270,81,max,INK,heavy,LEFT);
            boolean cash="Cash".equals(bill.method);
            box(c,x,337,max,cash?176:94,22,INK);
            float left=x+22,edge=x+max-22;
            label(c,cash?"Total paid":bill.method,left,382,24,max*.43f,WHITE,medium,LEFT);
            label(c,total,edge,382,33,max*.43f,WHITE,heavy,RIGHT);
            if(cash){
                label(c,"Cash received",left,423,21,max*.45f,WHITE,medium,LEFT);
                label(c,tender,edge,423,23,max*.40f,WHITE,medium,RIGHT);
                label(c,"Change",left,473,27,max*.39f,MINT,heavy,LEFT);
                label(c,change,edge,473,36,max*.49f,MINT,heavy,RIGHT);
            }
            label(c,"Salamat po! See you again soon.",x,cash?551:478,24,max,TEAL,medium,LEFT);
        }
    }
    private void order(Canvas c,float w,float h,long age){
        float split=w*.645f,center=(w+split)/2,rail=w-split,pad=32;
        c.drawColor(WHITE);
        box(c,split,0,rail,h,0,SOFT);
        float foot=Math.max(h*.57f,h-252);
        color(0xffb4edd3);c.drawCircle(center,foot*.51f,Math.min(rail*.433f,foot*.42f),pen);
        art(c,center,foot*.50f,Math.min(rail*.80f,foot*.81f),0);
        box(c,split+16,foot,rail-32,h-foot-16,26,INK);
        float height=h-foot-16;
        label(c,"Total due",center,foot+height*.22f,25,rail-56,MINT,medium,CENTER);
        label(c,total,center,foot+height*.51f,Math.min(72,rail*.195f),rail-58,WHITE,heavy,CENTER);
        label(c,bill.method.isEmpty()?"SGD":bill.method+"  ·  SGD",center,foot+height*.81f,22,rail-48,0xffc5d6de,medium,CENTER);
        brand(c,pad,18,64);
        box(c,split-151,32,119,40,20,SOFT);
        label(c,count,split-91.5f,52,20,104,TEAL,medium,CENTER);
        float top=105;
        int rows=Math.max(1,(int)((h-top-34)/87));
        int pages=(bill.lines.length+rows-1)/rows;page%=pages;
        float step=(h-top-34)/rows;
        for(int i=0;i<rows&&page*rows+i<bill.lines.length;i++){
            CustomerBill.Line line=bill.lines[page*rows+i];
            float y=top+i*step;
            boolean recent=i==0&&page==0;
            float motion=recent?Math.max(0,1-age/320f):0;
            if(recent){
                box(c,16,y,split-32,step-4,16,SOFT);
                box(c,16,y+12,5,step-28,3,TEAL);
            }else box(c,pad,y+step-2,split-pad*2,1,0,0xffdce5e4);
            float left=pad+6+motion*motion*22;
            label(c,line.name,left,y+step*.33f,26,split*.67f-32,recent?TEAL:INK,medium,LEFT);
            label(c,line.units,left,y+step*.69f,20,split*.58f,GRAY,Typeface.DEFAULT,LEFT);
            label(c,line.amount,split-pad-5,y+step*.49f,28,split*.26f,recent?TEAL:INK,heavy,RIGHT);
        }
        if(pages>1){
            label(c,"Page "+(page+1)+" of "+pages,split/2,h-17,16,split-40,GRAY,medium,CENTER);
            postDelayed(nextPage,4500);
        }
    }
}
