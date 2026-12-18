import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

// Render the store name into the launcher icon so it survives launcher label settings.
public class Brand {
    static final Color INK=new Color(0x10273b),MINT=new Color(0x42deb1);
    static void line(Graphics2D g,String text,Color color,int top,int width,int height){
        Font f=new Font("Arial Black",Font.PLAIN,160);
        Shape outlines=f.createGlyphVector(g.getFontRenderContext(),text).getOutline();
        Rectangle2D b=outlines.getBounds2D();
        AffineTransform t=AffineTransform.getTranslateInstance((512-width)/2.0,top);
        t.scale(width/b.getWidth(),height/b.getHeight());
        t.translate(-b.getX(),-b.getY());
        g.setColor(color);
        g.fill(t.createTransformedShape(outlines));
    }
    public static void main(String[] args)throws Exception {
        BufferedImage icon=new BufferedImage(512,512,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=icon.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(INK);
        g.fillRoundRect(0,0,512,512,110,110);
        for(int i=0;i<5;i++){
            g.setColor(i%2==0?MINT:Color.WHITE);
            int x=66+76*i,y=96+64*i;
            Path2D canopy=new Path2D.Double();
            canopy.moveTo(y,42);canopy.lineTo(y+64,42);
            canopy.lineTo(x+76,90);canopy.curveTo(x+76,133,x,133,x,90);
            canopy.closePath();g.fill(canopy);
        }
        line(g,"ASIA",MINT,168,396,161);
        line(g,"MINIMART",Color.WHITE,369,392,72);
        g.dispose();
        ImageIO.write(icon,"png",new File(args[0]));
    }
}
