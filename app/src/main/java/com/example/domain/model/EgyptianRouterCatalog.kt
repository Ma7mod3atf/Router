package com.example.domain.model

object EgyptianRouterCatalog {

    val allModels: List<KnownRouterModel> = listOf(
        // Highlighted exact match from user's screenshot
        KnownRouterModel(
            id = "zte_h188a_te",
            brand = "ZTE",
            modelName = "ZXHN H188A",
            firmwareHint = "V2.0.1EG1T14_TE / V2.0.x / V6.x",
            protocol = RouterProtocol.ZTE_LUA_V2,
            defaultIp = "192.168.1.1",
            defaultUser = "admin",
            passwordHint = "مكتوبة خلف الراوتر (حروف كبيرة وأرقام غالباً)",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT),
            supports5Ghz = true,
            generationTag = "VDSL2 AC1200"
        ),
        KnownRouterModel(
            id = "zte_h168n_v35",
            brand = "ZTE",
            modelName = "ZXHN H168N V3.5",
            firmwareHint = "V3.5 / V3.1 EG",
            protocol = RouterProtocol.ZTE_LUA_V2,
            defaultUser = "admin",
            passwordHint = "خلف الراوتر أو admin",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT),
            supports5Ghz = false,
            generationTag = "VDSL2"
        ),
        KnownRouterModel(
            id = "zte_h168n_old",
            brand = "ZTE",
            modelName = "ZXHN H168N V2 / V3.1",
            firmwareHint = "TE Data / Orange / Vodafone Old",
            protocol = RouterProtocol.ZTE_LEGACY_GCH,
            defaultUser = "admin",
            passwordHint = "admin أو المكتوبة خلف الراوتر",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT),
            supports5Ghz = false,
            generationTag = "ADSL/VDSL"
        ),
        KnownRouterModel(
            id = "zte_h108n",
            brand = "ZTE",
            modelName = "ZXHN H108N V2.5",
            firmwareHint = "TE Data / Orange / Etisalat ADSL",
            protocol = RouterProtocol.ZTE_LEGACY_GCH,
            defaultUser = "admin",
            passwordHint = "admin أو كلمة المرور المطبوعة على الملصق",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT, EgyptianIsp.VODAFONE),
            supports5Ghz = false,
            generationTag = "ADSL2+"
        ),
        KnownRouterModel(
            id = "zte_h288a_h196a",
            brand = "ZTE",
            modelName = "ZXHN H288A / H196A / H1600",
            firmwareHint = "WE VDSL / Super Vectoring",
            protocol = RouterProtocol.ZTE_LUA_V2,
            defaultUser = "admin",
            passwordHint = "مكتوبة خلف الراوتر",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE),
            supports5Ghz = true,
            generationTag = "VDSL2 / 35b"
        ),
        KnownRouterModel(
            id = "zte_f670l",
            brand = "ZTE",
            modelName = "ZXHN F670L / F680",
            firmwareHint = "WE / Orange Fiber ONT",
            protocol = RouterProtocol.ZTE_LUA_V2,
            defaultUser = "admin",
            passwordHint = "مكتوبة خلف الجهاز",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.ORANGE, EgyptianIsp.VODAFONE),
            supports5Ghz = true,
            generationTag = "Fiber GPON"
        ),
        KnownRouterModel(
            id = "huawei_dg8045",
            brand = "Huawei",
            modelName = "DG8045",
            firmwareHint = "WE / Vodafone VDSL",
            protocol = RouterProtocol.HUAWEI_SCRAM,
            defaultUser = "admin",
            passwordHint = "مكتوبة خلف الراوتر (Web Password)",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ETISALAT),
            supports5Ghz = false,
            generationTag = "VDSL2"
        ),
        KnownRouterModel(
            id = "huawei_hg630_v2",
            brand = "Huawei",
            modelName = "HG630 V2",
            firmwareHint = "TE Data / WE / Vodafone",
            protocol = RouterProtocol.HUAWEI_SCRAM,
            defaultUser = "admin",
            passwordHint = "خلف الراوتر أو admin",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT),
            supports5Ghz = false,
            generationTag = "VDSL2"
        ),
        KnownRouterModel(
            id = "huawei_hg633",
            brand = "Huawei",
            modelName = "HG633",
            firmwareHint = "WE / Etisalat VDSL Dual-Band",
            protocol = RouterProtocol.HUAWEI_SCRAM,
            defaultUser = "admin",
            passwordHint = "مكتوبة خلف الراوتر",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.ETISALAT, EgyptianIsp.VODAFONE),
            supports5Ghz = true,
            generationTag = "VDSL2 AC1200"
        ),
        KnownRouterModel(
            id = "huawei_dn8245v",
            brand = "Huawei",
            modelName = "DN8245V / DN8245V-56",
            firmwareHint = "WE VDSL / Super Vectoring 35b",
            protocol = RouterProtocol.HUAWEI_SCRAM,
            defaultUser = "admin",
            passwordHint = "مكتوبة خلف الراوتر",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ORANGE),
            supports5Ghz = true,
            generationTag = "VDSL2 / 35b"
        ),
        KnownRouterModel(
            id = "huawei_hg531",
            brand = "Huawei",
            modelName = "HG531 V1 / HG532n / HG532e",
            firmwareHint = "TE Data / Vodafone / Orange / Etisalat ADSL",
            protocol = RouterProtocol.HUAWEI_LEGACY,
            defaultUser = "admin",
            passwordHint = "admin أو المكتوبة خلف الراوتر",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT),
            supports5Ghz = false,
            generationTag = "ADSL2+"
        ),
        KnownRouterModel(
            id = "huawei_hg8145v5",
            brand = "Huawei",
            modelName = "HG8145V5 / HG8245Q2",
            firmwareHint = "WE / Orange Fiber ONT",
            protocol = RouterProtocol.HUAWEI_SCRAM,
            defaultUser = "admin",
            passwordHint = "خلف الجهاز أو telecomadmin",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.ORANGE, EgyptianIsp.VODAFONE),
            supports5Ghz = true,
            generationTag = "Fiber GPON"
        ),
        KnownRouterModel(
            id = "tplink_vn020",
            brand = "TP-Link",
            modelName = "VN020-F3 / TD-W9970 / Archer VR300",
            firmwareHint = "WE / Vodafone / Etisalat VDSL",
            protocol = RouterProtocol.TPLINK_DLINK,
            defaultUser = "admin",
            passwordHint = "خلف الراوتر أو admin",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.VODAFONE, EgyptianIsp.ETISALAT),
            supports5Ghz = false,
            generationTag = "VDSL2"
        ),
        KnownRouterModel(
            id = "tplink_w8961n",
            brand = "TP-Link",
            modelName = "TD-W8961N / TD-W8968",
            firmwareHint = "Classic ADSL2+",
            protocol = RouterProtocol.TPLINK_DLINK,
            defaultUser = "admin",
            passwordHint = "admin",
            supportedIsps = listOf(EgyptianIsp.WE, EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT, EgyptianIsp.VODAFONE),
            supports5Ghz = false,
            generationTag = "ADSL2+"
        ),
        KnownRouterModel(
            id = "dlink_2750u",
            brand = "D-Link",
            modelName = "DSL-2750U / DSL-124",
            firmwareHint = "Orange / Etisalat / TE Data ADSL",
            protocol = RouterProtocol.TPLINK_DLINK,
            defaultUser = "admin",
            passwordHint = "admin أو المكتوبة خلف الراوتر",
            supportedIsps = listOf(EgyptianIsp.ORANGE, EgyptianIsp.ETISALAT, EgyptianIsp.WE),
            supports5Ghz = false,
            generationTag = "ADSL2+"
        )
    )

    val dnsPresets: List<DnsPreset> = listOf(
        DnsPreset(
            name = "Cloudflare (الأسرع)",
            description = "استجابة سريعة وتصفح مستقر",
            primary = "1.1.1.1",
            secondary = "1.0.0.1"
        ),
        DnsPreset(
            name = "Google DNS",
            description = "مشهور وموثوق لمعظم المواقع",
            primary = "8.8.8.8",
            secondary = "8.8.4.4"
        ),
        DnsPreset(
            name = "AdGuard DNS",
            description = "حجب الإعلانات والتتبع تلقائياً",
            primary = "94.140.14.14",
            secondary = "94.140.15.15"
        ),
        DnsPreset(
            name = "العائلة الآمن (CleanBrowsing)",
            description = "حجب المحتوى الضار وغير المناسب",
            primary = "185.228.168.168",
            secondary = "185.228.169.168"
        )
    )

    val commonGateways: List<String> = listOf(
        "192.168.1.1",
        "192.168.0.1",
        "192.168.100.1",
        "192.168.8.1",
        "192.168.2.1",
        "10.0.0.1"
    )
}
