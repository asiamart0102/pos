package sg.asiaminimart.pos;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

final class Webhook {
    // The old cloud backend and analytics services are never valid sales destinations.
    static String host(String value){
        URI uri;
        try{uri=new URI(value);}
        catch(URISyntaxException e){throw new IllegalArgumentException("Enter a valid HTTPS webhook URL");}
        String host=uri.getHost();
        if(!"https".equalsIgnoreCase(uri.getScheme()) || host==null || uri.getUserInfo()!=null ||
            uri.getFragment()!=null || uri.getPort()>65535 || uri.getPort()==0)
            throw new IllegalArgumentException("Use HTTPS with a hostname and no embedded username");
        host=host.toLowerCase(Locale.US).replaceFirst("\\.+$","");
        for(String domain:new String[]{"multipos.cloud","multipos.com","multicloud.pos","posthog.com","posthog.net"}){
            if(host.equals(domain)||host.endsWith("."+domain))
                throw new IllegalArgumentException("This destination is blocked for sales notifications");
        }
        return host;
    }
}
