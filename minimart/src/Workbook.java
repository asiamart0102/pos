package sg.asiaminimart.pos;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.math.BigDecimal;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

final class Workbook extends DefaultHandler {
    interface Target { void row(String name,String group,String code,long price,Long costMills); }
    private final List<String> strings=new ArrayList<>();
    private final Map<String,String> row=new HashMap<>();
    private final StringBuilder value=new StringBuilder();
    private final Target target;
    private String key,type,name,group,code,price,cost;
    private boolean reading,shared;
    private int line,count;

    Workbook(Target target){this.target=target;}
    int read(File file) throws Exception {
        strings.clear();row.clear();line=count=0;name=group=code=price=cost=null;
        try(ZipFile zip=new ZipFile(file)){
            shared=true;
            if(zip.getEntry("xl/sharedStrings.xml")!=null) parse(zip,"xl/sharedStrings.xml");
            shared=false;
            parse(zip,"xl/worksheets/sheet1.xml");
        }
        if(count==0) throw new IOException("No products found");
        return count;
    }
    void parse(ZipFile zip,String path) throws Exception {
        ZipEntry e=zip.getEntry(path);
        if(e==null || e.getSize()>24*1024*1024L) throw new IOException("Missing or oversized sheet");
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        try(InputStream stream=zip.getInputStream(e)){
            factory.newSAXParser().parse(stream,this);
        }
    }
    public InputSource resolveEntity(String pub,String sys) throws SAXException {throw new SAXException("External entity");}
    public void startElement(String uri,String local,String q,Attributes a){
        if(local.equals("row")) {row.clear();line++;}
        if(local.equals("c")){
            key=a.getValue("r").replaceAll("[0-9]","");
            type=a.getValue("t");
        }
        if(local.equals("si")||local.equals("c"))value.setLength(0);
        if(local.equals("t")||local.equals("v"))reading=true;
    }
    public void characters(char[] chars,int start,int length) {
        if(reading) value.append(chars,start,length);
    }
    public void endElement(String uri,String local,String q) throws SAXException {
        reading=false;
        if(shared){
            if(local.equals("si")) strings.add(value.toString());
            return;
        }
        if(local.equals("c") && value.length()>0){
            String v=value.toString();
            row.put(key,("s".equals(type)?strings.get(Integer.parseInt(v)):v).trim());
        }
        if(!local.equals("row") || row.isEmpty())return;
        if(name==null){
            for(Map.Entry<String,String> col:row.entrySet()){
                String h=col.getValue().replace("（必填）","").replace("(必填)","").toLowerCase(Locale.ROOT);
                if(h.equals("名称")||h.equals("name"))name=col.getKey();
                if(h.equals("分类")||h.equals("category"))group=col.getKey();
                if(h.equals("条码")||h.equals("barcode"))code=col.getKey();
                if(h.equals("销售价")||h.equals("price"))price=col.getKey();
                if(h.equals("进货价")||h.equals("cost")||h.equals("cost price"))cost=col.getKey();
            }
            if(name==null||code==null||price==null)throw new SAXException("Expected 名称, 条码 and 销售价");
        }else{
            try{
                if(!row.containsKey(name)||!row.containsKey(code)||!row.containsKey(price))throw new IllegalArgumentException("Missing name, barcode or price");
                long cents=new BigDecimal(row.get(price)).movePointRight(2).longValueExact();
                Long mills=cost==null?null:costMills(row.get(cost));
                target.row(row.get(name),row.containsKey(group)?row.get(group):"General",row.get(code),cents,mills);
                count++;
            }catch(RuntimeException e){throw new SAXException("Row "+line+" • "+e.getMessage(),e);}
        }
    }
    static Long costMills(String value){
        if(value==null||value.trim().isEmpty())return null;
        try{
            BigDecimal cost=new BigDecimal(value.trim());
            if(cost.signum()>=0 && cost.compareTo(new BigDecimal("1000000"))<0)
                return cost.movePointRight(3).longValueExact();
        }catch(NumberFormatException|ArithmeticException ignored){}
        throw new IllegalArgumentException("Enter a non-negative cost price with up to three decimal places");
    }
}
