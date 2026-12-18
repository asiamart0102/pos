package sg.asiaminimart.pos;

import java.io.*;
import java.util.*;

// BIFF8 text-cell export from 收银员业绩. Read regular OLE sectors on demand.
final class SalesXls {
    interface Target { void accept(String[] row) throws Exception; }
    private static final String[] HEADER="日期 收银员 条码 商品名称 商品分类 销售价 数量 总价 实收 利润 类型".split(" ");
    private final RandomAccessFile file;
    private final byte[] sector=new byte[512];
    private int[] fat;
    private int next,offset=512,left;
    private final BitSet visited=new BitSet();
    private final byte[] record=new byte[8224];
    private int size,pos;

    private SalesXls(RandomAccessFile file){this.file=file;}
    static void read(File source,Target target)throws Exception{
        try(RandomAccessFile f=new RandomAccessFile(source,"r")){
            SalesXls x=new SalesXls(f);
            x.open();
            x.rows(target);
        }catch(EOFException e){throw new IOException("Incomplete sales workbook");}
    }
    private static void require(boolean ok)throws IOException{
        if(!ok)throw new IOException("Expected the original 收银员业绩 .xls export (11 text columns)");
    }
    private static int word(byte[] b,int i){return (b[i]&255)|((b[i+1]&255)<<8);}
    private static int number(byte[] b,int i){return word(b,i)|(word(b,i+2)<<16);}
    private void load(int index)throws IOException{
        require(index>=0 && index<fat.length);
        file.seek(512L*(index+1));file.readFully(sector);
    }
    private void open()throws IOException{
        byte[] h=new byte[512];file.readFully(h);
        require(number(h,0)==0xe011cfd0 && number(h,4)==0xe11ab1a1 && word(h,30)==9);
        int count=number(h,44);
        require(count>0 && count<=109 && file.length()<=512L*(1+128*count));
        fat=new int[count*128];
        for(int i=0;i<count;i++){
            load(number(h,76+4*i));
            for(int j=0;j<128;j++)fat[i*128+j]=number(sector,4*j);
        }
        for(int d=number(h,48);d>=0;d=fat[d]){
            load(d);require(!visited.get(d));visited.set(d);
            for(int i=0;i<512;i+=128){
                if(sector[i+66]==2 && word(sector,i+64)==18 &&
                   "Workbook".equals(new String(sector,i,16,"UTF-16LE"))){
                    next=number(sector,i+116);left=number(sector,i+120);
                    require(left>=4096 && left<=file.length());return;
                }
            }
        }
        require(false);
    }
    private int octet()throws IOException{
        if(left--<=0)throw new EOFException();
        if(offset==512){
            load(next);require(!visited.get(next));visited.set(next);
            next=fat[next];offset=0;
        }
        return sector[offset++]&255;
    }
    private int advance()throws IOException{
        int id=octet()|(octet()<<8);
        size=octet()|(octet()<<8);pos=0;require(size<=record.length);
        for(int i=0;i<size;i++)record[i]=(byte)octet();
        return id;
    }
    private String[] strings()throws IOException{
        require(size>=8);
        int count=number(record,4);require(count>0 && count<=50000);
        String[] values=new String[count];pos=8;
        int chars=0;
        for(int i=0;i<count;i++){
            if(pos==size)require(advance()==0x3c);
            require(pos+3<=size);
            int len=word(record,pos),wide=record[pos+2];pos+=3;
            chars+=len;require(len<=1024 && chars<=1500000 && (wide==0||wide==1));
            StringBuilder s=new StringBuilder(len);
            while(len-->0){
                if(pos==size){
                    require(advance()==0x3c && size>=2);
                    wide=record[pos++];require(wide==0||wide==1);
                }
                require(pos+wide<size);
                s.append((char)(wide==0?record[pos]&255:word(record,pos)));pos+=1+wide;
            }
            values[i]=s.toString().trim();
        }
        return values;
    }
    private void rows(Target target)throws Exception{
        String[] values=null;
        int sheets=0,id;
        while((id=advance())!=10){
            if(id==0x85)sheets++;
            if(id==0xfc){require(values==null);values=strings();}
        }
        require(sheets==1 && values!=null && advance()==0x809);
        int current=-1;
        String[] row=new String[11];
        while((id=advance())!=10){
            if(id!=0xfd){
                // Never silently omit numeric, formula or inline text sales.
                require(id!=0x203 && id!=0x27e && id!=0xbd && id!=6 && id!=0x204 && id!=0x205 && id!=0xd6);
                continue;
            }
            require(size==10);
            int r=word(record,0),c=word(record,2),index=number(record,6);
            if(r!=current){
                require(r==current+1);
                if(current>=0)emit(current,row,target);
                Arrays.fill(row,null);current=r;
            }
            require(c<11 && row[c]==null && index>=0 && index<values.length);
            row[c]=values[index];
        }
        require(current>0);emit(current,row,target);
    }
    private void emit(int index,String[] row,Target target)throws Exception{
        if(index==0){require(Arrays.equals(row,HEADER));return;}
        try{
            for(String value:row)Store.check(value!=null,"Missing column");
            target.accept(row);
        }catch(IllegalArgumentException e){throw new IOException("Row "+(index+1)+" • "+e.getMessage(),e);}
    }
}
