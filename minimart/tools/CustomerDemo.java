import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.*;
import javax.imageio.metadata.*;
import javax.imageio.stream.ImageOutputStream;

// Assemble the frames produced by DisplayRenderTest with -Ddemo=true.
public class CustomerDemo {
    public static void main(String[] args) throws Exception {
        ImageWriter gif = ImageIO.getImageWritersByFormatName("gif").next();
        File file = new File("minimart/preview/CustomerDemo.gif");
        try (ImageOutputStream output = ImageIO.createImageOutputStream(file)) {
            gif.setOutput(output);
            gif.prepareWriteSequence(null);
            for (int i = 0; i < 108; i++) {
                BufferedImage src = ImageIO.read(new File(".build/customer-frames/"+i+".png"));
                BufferedImage frame = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics g = frame.createGraphics();
                g.drawImage(src,0,0,null);
                g.dispose();
                IIOMetadata m = gif.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(frame), gif.getDefaultWriteParam());
                String format = m.getNativeMetadataFormatName();
                IIOMetadataNode root = (IIOMetadataNode)m.getAsTree(format);
                IIOMetadataNode control = (IIOMetadataNode)root.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("delayTime","10");
                control.setAttribute("disposalMethod","none");
                control.setAttribute("transparentColorFlag","FALSE");
                if (i == 0) {
                    IIOMetadataNode extensions = new IIOMetadataNode("ApplicationExtensions");
                    IIOMetadataNode loop = new IIOMetadataNode("ApplicationExtension");
                    loop.setAttribute("applicationID","NETSCAPE");
                    loop.setAttribute("authenticationCode","2.0");
                    loop.setUserObject(new byte[]{1,0,0});
                    extensions.appendChild(loop);
                    root.appendChild(extensions);
                }
                m.setFromTree(format,root);
                gif.writeToSequence(new IIOImage(frame,null,m),gif.getDefaultWriteParam());
            }
            gif.endWriteSequence();
        } finally {
            gif.dispose();
        }
    }
}
