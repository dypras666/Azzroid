package java.util;

/** A currency by its ISO 4217 code. */
public final class Currency implements java.io.Serializable {
    /** Code, number, digits after the point, symbol, name, and the countries that use it. */
    private static final String TABLE = "IDR 360 2 Rp Indonesian_Rupiah ID;USD 840 2 $ US_Dollar US,EC,SV,PR,GU,TL,ZW,PA;EUR 978 2 \u20ac Euro DE,FR,ES,IT,NL,BE,AT,PT,IE,FI,GR,SK,SI,EE,LV,LT,LU,MT,CY,HR,MC,SM,VA,ME;GBP 826 2 \u00a3 British_Pound GB,GG,JE,IM;JPY 392 0 \u00a5 Japanese_Yen JP;CNY 156 2 CN\u00a5 Chinese_Yuan CN;"
        + "MYR 458 2 RM Malaysian_Ringgit MY;SGD 702 2 S$ Singapore_Dollar SG;THB 764 2 \u0e3f Thai_Baht TH;PHP 608 2 \u20b1 Philippine_Peso PH;VND 704 0 \u20ab Vietnamese_Dong VN;KRW 410 0 \u20a9 South_Korean_Won KR;INR 356 2 \u20b9 Indian_Rupee IN,BT;AUD 036 2 A$ Australian_Dollar AU,NR,KI,TV;NZD 554 2 NZ$ New_Zealand_Dollar NZ;CAD 124 2 CA$ Canadian_Dollar CA;"
        + "CHF 756 2 CHF Swiss_Franc CH,LI;SEK 752 2 SEK Swedish_Krona SE;NOK 578 2 NOK Norwegian_Krone NO;DKK 208 2 DKK Danish_Krone DK,GL,FO;PLN 985 2 PLN Polish_Zloty PL;CZK 203 2 CZK Czech_Koruna CZ;HUF 348 2 HUF Hungarian_Forint HU;RON 946 2 RON Romanian_Leu RO;BGN 975 2 BGN Bulgarian_Lev BG;RUB 643 2 RUB Russian_Ruble RU;UAH 980 2 UAH Ukrainian_Hryvnia UA;TRY 949 2 TRY Turkish_Lira TR;"
        + "ILS 376 2 \u20aa Israeli_New_Shekel IL;SAR 682 2 SAR Saudi_Riyal SA;AED 784 2 AED United_Arab_Emirates_Dirham AE;QAR 634 2 QAR Qatari_Riyal QA;KWD 414 3 KWD Kuwaiti_Dinar KW;BHD 048 3 BHD Bahraini_Dinar BH;OMR 512 3 OMR Omani_Rial OM;JOD 400 3 JOD Jordanian_Dinar JO;EGP 818 2 EGP Egyptian_Pound EG;MAD 504 2 MAD Moroccan_Dirham MA;TND 788 3 TND Tunisian_Dinar TN;"
        + "ZAR 710 2 ZAR South_African_Rand ZA;NGN 566 2 NGN Nigerian_Naira NG;KES 404 2 KES Kenyan_Shilling KE;GHS 936 2 GHS Ghanaian_Cedi GH;BRL 986 2 R$ Brazilian_Real BR;MXN 484 2 MX$ Mexican_Peso MX;ARS 032 2 ARS Argentine_Peso AR;CLP 152 0 CLP Chilean_Peso CL;COP 170 2 COP Colombian_Peso CO;PEN 604 2 PEN Peruvian_Sol PE;UYU 858 2 UYU Uruguayan_Peso UY;"
        + "PKR 586 2 PKR Pakistani_Rupee PK;BDT 050 2 BDT Bangladeshi_Taka BD;LKR 144 2 LKR Sri_Lankan_Rupee LK;NPR 524 2 NPR Nepalese_Rupee NP;MMK 104 2 MMK Myanmar_Kyat MM;KHR 116 2 KHR Cambodian_Riel KH;LAK 418 2 LAK Laotian_Kip LA;BND 096 2 BND Brunei_Dollar BN;TWD 901 2 NT$ New_Taiwan_Dollar TW;HKD 344 2 HK$ Hong_Kong_Dollar HK;MOP 446 2 MOP Macanese_Pataca MO;"
        + "MNT 496 2 MNT Mongolian_Tugrik MN;KZT 398 2 KZT Kazakhstani_Tenge KZ;UZS 860 2 UZS Uzbekistani_Som UZ;IRR 364 2 IRR Iranian_Rial IR;IQD 368 3 IQD Iraqi_Dinar IQ;LBP 422 2 LBP Lebanese_Pound LB;ISK 352 0 ISK Icelandic_Kr\u00f3na IS;RSD 941 2 RSD Serbian_Dinar RS;GEL 981 2 GEL Georgian_Lari GE;AMD 051 2 AMD Armenian_Dram AM;AZN 944 2 AZN Azerbaijani_Manat AZ;"
        + "XAU 959 -1 XAU Gold -;XAG 961 -1 XAG Silver -;XXX 999 -1 \u00a4 Unknown_Currency -";
    private static final Map<String, Currency> ALL = new LinkedHashMap<>();
    static { for (String s : TABLE.split(";")) { String[] f = s.split(" "); ALL.put(f[0], new Currency(f)); } }
    private final String code, symbol, name, places;
    private final int number, digits;

    private Currency(String[] f) { code = f[0]; number = Integer.parseInt(f[1]); digits = Integer.parseInt(f[2]); symbol = f[3]; name = f[4].replace('_', ' '); places = "," + f[5] + ","; }
    public static Currency getInstance(String code) { Currency c = ALL.get(Objects.requireNonNull(code)); if (c == null) throw new IllegalArgumentException("Unsupported ISO 4217 currency code: " + code); return c; }
    public static Currency getInstance(Locale l) {
        String place = l.getCountry();
        if (place.length() != 2) throw new IllegalArgumentException("Unsupported ISO 3166 country: " + l);
        for (Currency c : ALL.values()) if (c.places.contains("," + place + ",")) return c;
        return null;
    }
    public static Set<Currency> getAvailableCurrencies() { return new LinkedHashSet<>(ALL.values()); }
    public String getCurrencyCode() { return code; }
    public String getSymbol() { return getSymbol(Locale.getDefault()); }
    public String getSymbol(Locale l) {
        // At home the short form is enough.
        if (symbol.length() > 1 && symbol.endsWith("$") && places.contains("," + l.getCountry() + ",")) return "$";
        return code.equals("IDR") && !l.getLanguage().equals("in") && !l.getLanguage().equals("id") ? "IDR" : code.equals("USD") && l.getLanguage().startsWith("i") && l.getCountry().equals("ID") ? "US$" : symbol;
    }
    public int getDefaultFractionDigits() { return digits; }
    public int getNumericCode() { return number; }
    public String getNumericCodeAsString() { return String.format("%03d", number); }
    public String getDisplayName() { return name; }
    public String getDisplayName(Locale l) { return name; }
    @Override public String toString() { return code; }
}
