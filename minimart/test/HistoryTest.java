package sg.asiaminimart.pos;

import java.io.File;
import org.json.*;

public class HistoryTest {
    public static void main(String[] args)throws Exception{
        Store s=new Store(new android.content.Context());
        History h=new History(s);
        File source=new File(args[0]);
        if(source.isDirectory())source=new File(source,"收银员业绩 (1).xls");
        JSONObject p=h.load(source,false);
        System.out.println(p);
        assert s.number("SELECT count(*) FROM history")==0;
        assert p.getInt("added")==8714;
        assert p.toString().equals(h.load(source,true).toString());
        assert h.load(source,true).getInt("added")==0;
        JSONObject data=h.report("");
        System.out.println(data.getJSONArray("periods"));
        assert data.getInt("days")==161 && data.getInt("lines")==8714;
        assert data.getLong("refunds")==120 && data.getLong("net")==p.getLong("net");
        assert data.getJSONArray("products").length()==10;
        assert h.report("2026-09").getLong("refunds")==120;
        assert h.report("2026-07").getLong("lines")>0;
        assert s.number("SELECT count(*) FROM sale")==8713;
        assert s.number("SELECT count(*) FROM refund")==0;
        Store.Totals totals=new Store.Totals(s.report(new JSONObject().put("day","2026-06-12").put("end","2026-12-01").put("trends",true)));
        assert totals.unknown==3927980 && totals.sales-totals.refunds==3927980 && totals.imported==8713;
        JSONObject snap=s.report(new JSONObject().put("day","2026-09-10").put("handover",true));
        assert s.entries(snap,1,0).getJSONObject(0).getLong("amount")==120;
        assert new Store.Totals(snap).unknown==s.dayNet("2026-09-10");
        assert s.detail("-1").getJSONArray("items").length()==1;
        assert BotReport.reply(s,"/month 2026-11","2026-12-12").contains("11494.31");
        assert BotReport.reply(s,"/refunds 2026-09-10","2026-12-12").contains("Refunds (1)  1.20");
        assert BotReport.reply(s,"/top10 2026-09-10","2026-12-12").contains("1. ");
        assert BotReport.reply(s,"/profit 2026-09-10","2026-12-12").contains("Known lines only");
    }
}
