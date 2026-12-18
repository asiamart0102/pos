package sg.asiaminimart.pos;

public class WebhookTest {
    public static void main(String[] args){
        for(String url:new String[]{"http://example.org/test","https://multipos.cloud","https://UPLOAD.MultiPos.cloud./x",
                "https://user@webhook.test/","https://eu.i.posthog.com/test","https://posthog.net",
                "https://multicloud.pos","https://manager.multipos.cloud:8443","https://%6dultipos.cloud",
                "https://example.test\\@multipos.cloud","file:///data/records"}){
            try{Webhook.host(url);throw new AssertionError(url);}
            catch(IllegalArgumentException expected){}
        }
        assert "example.test".equals(Webhook.host("https://EXAMPLE.test:8443/path?secret=example"));
        assert "192.168.43.25".equals(Webhook.host("https://192.168.43.25/pos"));
        System.out.println("Webhook destination checks passed without sending data");
    }
}
