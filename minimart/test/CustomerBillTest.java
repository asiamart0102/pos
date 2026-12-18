package sg.asiaminimart.pos;

import org.json.*;

public class CustomerBillTest {
    public static void main(String[] args) throws Exception {
        JSONArray items=new JSONArray();
        JSONObject event=new JSONObject().put("items",items);
        CustomerBill empty=new CustomerBill(event);
        assert empty.lines.length==0 && empty.total==0 && !empty.paid;
        items.put(new JSONObject().put("name","Oreo").put("qty",3).put("price",75).put("loose",true));
        items.put(new JSONObject().put("name","Milk").put("qty",1).put("price",280));
        CustomerBill active=new CustomerBill(event);
        assert active.count==4 && active.total==505;
        assert active.lines[0].name.equals("Loose · Oreo");
        assert active.lines[0].amount.equals("$2.25");
        assert active.lines[1].units.equals("1 × $2.80");
        CustomerBill paid=new CustomerBill(event.put("method","Cash").put("paid",true).put("tender",1000));
        assert paid.paid && paid.method.equals("Cash") && paid.tender-paid.total==495;
        System.out.println("Customer bill tests passed");
    }
}
