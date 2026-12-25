package java.security.spec;

public class MGF1ParameterSpec implements AlgorithmParameterSpec {
    public static final MGF1ParameterSpec SHA1 = new MGF1ParameterSpec("SHA-1"), SHA224 = new MGF1ParameterSpec("SHA-224"), SHA256 = new MGF1ParameterSpec("SHA-256"), SHA384 = new MGF1ParameterSpec("SHA-384"), SHA512 = new MGF1ParameterSpec("SHA-512");
    private final String mdName;
    public MGF1ParameterSpec(String mdName) { if (mdName == null) throw new NullPointerException("digest algorithm is null"); this.mdName = mdName; }
    public String getDigestAlgorithm() { return mdName; }
    @Override public String toString() { return "MGF1ParameterSpec[hashAlgorithm=" + mdName + "]"; }
}
