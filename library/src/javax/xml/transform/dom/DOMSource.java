package javax.xml.transform.dom;

import javax.xml.transform.Source;
import org.w3c.dom.Node;

public class DOMSource implements Source {
    public static final String FEATURE = "http://javax.xml.transform.dom.DOMSource/feature";
    private Node node;
    private String systemId;

    public DOMSource() {}
    public DOMSource(Node n) { node = n; }
    public DOMSource(Node node, String systemID) { this.node = node; systemId = systemID; }
    public void setNode(Node node) { this.node = node; }
    public Node getNode() { return node; }
    @Override public void setSystemId(String systemID) { systemId = systemID; }
    @Override public String getSystemId() { return systemId; }
    @Override public boolean isEmpty() { return systemId == null && node == null; }
}
