package com.eastern.netease;

import java.util.Map;

/**
 * 网易客户端版本 → bootstrap/client.dat MD5 映射
 * （Fantnel Nirvana.Cipher Md5Mapping + EastSideNEL Md5Mapping 合并表）。
 * join server 消息中作为客户端完整性证明。
 */
public final class Md5Mapping {

    public record Md5Pair(String bootstrapMd5, String datFileMd5) {
    }

    private static final Map<String, Md5Pair> MAPPING = Map.ofEntries(
            Map.entry("1.7.10", new Md5Pair("A895FE657915D58F55919CEACD30209D", "538D33D5F35EF01736EDA30F94C61DF6")),
            Map.entry("1.8.9", new Md5Pair("A895FE657915D58F55919CEACD30209D", "0CF2074AA7D4B543E35A3D6BB57AF861")),
            Map.entry("1.12.2", new Md5Pair("A895FE657915D58F55919CEACD30209D", "51581ADD89B8AC5A0D8CCDD0E33EE1DE")),
            Map.entry("1.16", new Md5Pair("7B101583C3965371B89A3C9115B27526", "B0712F34B0A584D05D9D29FA68759E29")),
            Map.entry("1.18", new Md5Pair("C3BD2115F23F6FE4B2ADCC7FC4DEFFEA", "56677A2BB31E18246FA241FB02E16D0E")),
            Map.entry("1.20", new Md5Pair("2A7A476411A1687A56DC6848829C1AE4", "D285CBF97D9BA30D3C445DBF1C342634")),
            Map.entry("1.21", new Md5Pair("684528BF492A84489F825F5599B3E1C6", "574033E7E4841D8AC4C14D7FA5E05337")),
            Map.entry("1.21.8", new Md5Pair("5BF6153C69DD28951A699F7F834EFE1A", "C9906B5809A92C73299279E562A78D81"))
    );

    private Md5Mapping() {
    }

    public static Md5Pair get(String version) {
        Md5Pair pair = MAPPING.get(version);
        if (pair == null) {
            throw new IllegalArgumentException("不受支持的游戏版本: " + version);
        }
        return pair;
    }

    public static boolean isSupported(String version) {
        return MAPPING.containsKey(version);
    }

    /** 支持的版本列表（错误提示用）。 */
    public static java.util.List<String> supportedVersions() {
        return java.util.List.copyOf(MAPPING.keySet());
    }
}
