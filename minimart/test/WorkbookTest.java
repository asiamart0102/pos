package sg.asiaminimart.pos;
import java.io.*;
import java.util.*;
public class WorkbookTest {
    public static void main(String[] args) throws Exception {
        Map<String,Long> prices=new HashMap<>();
        Map<String,Long> costs=new HashMap<>();
        int count=new Workbook((name,group,code,cents,mills)->{
            costs.put(code,mills);
            if(name.isEmpty()||code.isEmpty()||prices.put(code,cents)!=null)throw new AssertionError(code);
        }).read(new File(args[0]));
        if(count!=2252 || prices.get("000011237013")!=180 || prices.get("hunts448000221000")!=150)throw new AssertionError();
        assert costs.get("hunts448000221000")==870 && costs.containsValue(759L);
        assert costs.values().stream().filter(x->x!=null && x%10!=0).count()==71;
        assert Workbook.costMills("")==null && Workbook.costMills("0")==0;
        for(String bad:new String[]{"-1","1.0001","abc"})try{Workbook.costMills(bad);throw new AssertionError();}catch(IllegalArgumentException expected){}
        System.out.println(count+" unique codes. Leading zeros and alphanumeric price checks passed.");
    }
}
