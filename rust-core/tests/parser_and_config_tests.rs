use base64::engine::general_purpose::STANDARD;
use base64::Engine;
use serde_json::Value;
use veyro_core::parser::{
    decode_profile_title, parse_hysteria2_uri, parse_subscription_payload,
    parse_subscription_with_meta, parse_userinfo_meta, parse_vless_uri,
};
use veyro_core::xray_config::build_xray_config;

#[test]
fn test_parse_reality_with_fragment_and_generate_config() {
    let fm_json = r#"{"tcp":[{"type":"fragment","settings":{"delay":"0","length":"10-30","packets":"tlshello"}}]}"#;
    let fm_encoded = urlencoding::encode(fm_json);
    let name_encoded = urlencoding::encode("Finland 🇫🇮 Reality");

    let uri = format!(
        "vless://11111111-2222-3333-4444-555555555555@example.com:443\
         ?encryption=none&security=reality&flow=xtls-rprx-vision\
         &sni=www.microsoft.com&fp=firefox&pbk=AbCdEfGhIjKlMnOpQrStUvWxYz0123456789\
         &sid=a1b2c3d4&spx=%2F&alpn=h2,http%2F1.1&type=tcp&fm={fm_encoded}#{name_encoded}"
    );

    let server = parse_vless_uri(&uri).expect("Should parse VLESS Reality URI");
    assert_eq!(server.uuid, "11111111-2222-3333-4444-555555555555");
    assert_eq!(server.address, "example.com");
    assert_eq!(server.port, 443);
    assert_eq!(server.name, "Finland 🇫🇮 Reality");
    assert_eq!(server.security, "reality");
    assert_eq!(server.flow.as_deref(), Some("xtls-rprx-vision"));
    assert_eq!(server.sni.as_deref(), Some("www.microsoft.com"));
    assert_eq!(server.fingerprint.as_deref(), Some("firefox"));
    assert_eq!(
        server.public_key.as_deref(),
        Some("AbCdEfGhIjKlMnOpQrStUvWxYz0123456789")
    );
    assert_eq!(server.short_id.as_deref(), Some("a1b2c3d4"));
    assert_eq!(server.spider_x.as_deref(), Some("/"));
    assert_eq!(server.alpn, vec!["h2", "http/1.1"]);
    assert_eq!(server.fragment_json.as_deref(), Some(fm_json));

    let config_str = build_xray_config(&server).expect("Should generate Xray config");
    let root: Value = serde_json::from_str(&config_str).expect("Valid JSON");

    // Verify all inbounds listen strictly on 127.0.0.1
    let inbounds = root["inbounds"].as_array().unwrap();
    assert_eq!(inbounds.len(), 3);
    for inbound in inbounds {
        assert_eq!(inbound["listen"].as_str(), Some("127.0.0.1"));
    }

    // Verify stats, api, policy sections
    assert!(root["stats"].is_object());
    assert_eq!(root["api"]["tag"].as_str(), Some("api"));
    assert_eq!(
        root["policy"]["levels"]["0"]["statsUserUplink"].as_bool(),
        Some(true)
    );

    // Verify dialerProxy and fragment outbound
    let outbounds = root["outbounds"].as_array().unwrap();
    let proxy = outbounds
        .iter()
        .find(|o| o["tag"].as_str() == Some("proxy"))
        .unwrap();
    assert_eq!(
        proxy["streamSettings"]["sockopt"]["dialerProxy"].as_str(),
        Some("fragment")
    );

    let frag = outbounds
        .iter()
        .find(|o| o["tag"].as_str() == Some("fragment"))
        .unwrap();
    assert_eq!(frag["protocol"].as_str(), Some("freedom"));
    assert_eq!(
        frag["settings"]["fragment"]["length"].as_str(),
        Some("10-30")
    );
    assert_eq!(
        frag["settings"]["fragment"]["packets"].as_str(),
        Some("tlshello")
    );
    assert_eq!(
        frag["settings"]["fragment"]["interval"].as_str(),
        Some("0")
    );
}

#[test]
fn test_parse_xhttp_with_extra_and_xmux() {
    let extra_json = r#"{"xmux":{"maxConcurrency":"16-32","maxConnections":0},"headers":{"X-Custom":"veyro"},"scMaxEachPostBytes":1000000,"scMinPostsIntervalMs":30,"uplinkDataPlacement":"auto"}"#;
    let extra_encoded = urlencoding::encode(extra_json);

    let uri = format!(
        "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@xhttp.example.org:8443\
         ?security=tls&sni=xhttp.example.org&fp=chrome&type=xhttp\
         &path=%2Fxhttp-path&host=cdn.example.org&mode=packet-up&extra={extra_encoded}#XHTTP%20Node"
    );

    let server = parse_vless_uri(&uri).expect("Should parse XHTTP URI");
    assert_eq!(server.name, "XHTTP Node");
    assert_eq!(server.network, "xhttp");
    assert_eq!(server.path.as_deref(), Some("/xhttp-path"));
    assert_eq!(server.host.as_deref(), Some("cdn.example.org"));
    assert_eq!(server.xhttp_mode.as_deref(), Some("packet-up"));
    assert_eq!(server.xhttp_extra_json.as_deref(), Some(extra_json));

    let config_str = build_xray_config(&server).expect("Should generate XHTTP config");
    let root: Value = serde_json::from_str(&config_str).expect("Valid JSON");

    let proxy = root["outbounds"]
        .as_array()
        .unwrap()
        .iter()
        .find(|o| o["tag"].as_str() == Some("proxy"))
        .unwrap();
    let xhttp = &proxy["streamSettings"]["xhttpSettings"];

    assert_eq!(xhttp["path"].as_str(), Some("/xhttp-path"));
    assert_eq!(xhttp["host"].as_str(), Some("cdn.example.org"));
    assert_eq!(xhttp["mode"].as_str(), Some("packet-up"));
    assert_eq!(
        xhttp["extra"]["xmux"]["maxConcurrency"].as_str(),
        Some("16-32")
    );
    assert_eq!(
        xhttp["extra"]["scMaxEachPostBytes"].as_i64(),
        Some(1000000)
    );
    assert_eq!(xhttp["extra"]["scMinPostsIntervalMs"].as_i64(), Some(30));
    assert_eq!(
        xhttp["extra"]["uplinkDataPlacement"].as_str(),
        Some("auto")
    );
    assert_eq!(xhttp["extra"]["headers"]["X-Custom"].as_str(), Some("veyro"));
}

#[test]
fn test_parse_base64_and_plain_subscription_payload() {
    let line1 = "vless://11111111-1111-1111-1111-111111111111@node1.test:443?security=none&type=tcp#Node1";
    let line2 = "vless://22222222-2222-2222-2222-222222222222@[2001:db8::1]:443?security=tls&type=ws&path=%2Fws#Node2";
    let plain = format!("{line1}\n{line2}");
    let encoded = STANDARD.encode(plain.as_bytes());

    let from_plain = parse_subscription_payload(&plain);
    let from_b64 = parse_subscription_payload(&encoded);

    assert_eq!(from_plain.len(), 2);
    assert_eq!(from_b64.len(), 2);
    assert_eq!(from_b64[0].name, "Node1");
    assert_eq!(from_b64[1].address, "2001:db8::1");
    assert_eq!(from_b64[1].path.as_deref(), Some("/ws"));
    assert_eq!(from_b64[0].sort_order, 0);
    assert_eq!(from_b64[1].sort_order, 1);
}

#[test]
fn test_subscription_metadata_and_order() {
    let body = "\
#profile-title: base64:VmV5cm8gVklQ
#profile-update-interval: 6
#announce: Welcome to Veyro
vless://11111111-1111-1111-1111-111111111111@z-server.test:443?security=none#Z-First
vless://22222222-2222-2222-2222-222222222222@a-server.test:443?security=none#A-Second
";
    let res = parse_subscription_with_meta(
        body,
        Some(&decode_profile_title("base64:VmV5cm8gVklQ")),
        None,
        parse_userinfo_meta("upload=1048576; download=2097152; total=10737418240; expire=1800000000"),
        None,
    );
    assert_eq!(res.title.as_deref(), Some("Veyro VIP"));
    assert_eq!(res.update_interval_hours, Some(6));
    assert!(res.description.as_deref().unwrap().contains("Welcome to Veyro"));
    assert_eq!(res.used_traffic_bytes, Some(1048576 + 2097152));
    assert_eq!(res.total_traffic_bytes, Some(10737418240));
    assert_eq!(res.servers.len(), 2);
    assert_eq!(res.servers[0].name, "Z-First");
    assert_eq!(res.servers[0].sort_order, 0);
    assert_eq!(res.servers[1].name, "A-Second");
    assert_eq!(res.servers[1].sort_order, 1);
}

#[test]
fn test_parse_remnawave_xray_json_subscription() {
    let remnawave_json = r#"[
      {
        "remarks": "Estonia Remnawave",
        "outbounds": [
          {
            "protocol": "vless",
            "tag": "proxy",
            "settings": {
              "vnext": [{
                "address": "est.example.com",
                "port": 443,
                "users": [{ "id": "b14e19fc-afd0-4dcc-8914-b67ef909a860", "flow": "xtls-rprx-vision" }]
              }]
            },
            "streamSettings": {
              "network": "tcp",
              "security": "reality",
              "realitySettings": {
                "serverName": "est.example.com",
                "fingerprint": "firefox",
                "publicKey": "PUBKEY123",
                "shortId": "abcd",
                "spiderX": "/"
              },
              "sockopt": { "dialerProxy": "fragment" }
            }
          },
          {
            "protocol": "freedom",
            "tag": "fragment",
            "settings": {
              "fragment": { "packets": "tlshello", "length": "10-30", "interval": "0" }
            }
          }
        ]
      }
    ]"#;

    let servers = parse_subscription_payload(remnawave_json);
    assert_eq!(servers.len(), 1);
    let s = &servers[0];
    assert_eq!(s.name, "Estonia Remnawave");
    assert_eq!(s.description.as_deref(), Some("VLESS • REALITY"));
    assert_eq!(s.address, "est.example.com");
    assert_eq!(s.port, 443);
    assert_eq!(s.security, "reality");
    assert_eq!(s.public_key.as_deref(), Some("PUBKEY123"));
    assert!(s.fragment_json.is_some());
}

#[test]
fn test_parse_hysteria2_and_build_xray_config() {
    let uri = "hy2://secret_auth_pass@hy2.example.org:20000-50000/?sni=hy2.example.org&obfs=salamander&obfs-password=salapass12&hop-interval=25&up=50%20mbps&down=200%20mbps#Hy2%20Fast";
    let srv = parse_hysteria2_uri(uri).expect("Should parse Hysteria2 URI");
    assert_eq!(srv.protocol, "hysteria");
    assert_eq!(srv.name, "Hy2 Fast");
    assert_eq!(srv.description.as_deref(), Some("HYSTERIA2"));
    assert_eq!(srv.port, 20000);
    assert_eq!(srv.uuid, "secret_auth_pass");
    assert_eq!(srv.port_hopping.as_deref(), Some("20000-50000"));
    assert_eq!(srv.obfs.as_deref(), Some("salamander"));

    let cfg_json = build_xray_config(&srv).expect("Should build Hysteria2 Xray config");
    let root: Value = serde_json::from_str(&cfg_json).unwrap();
    let proxy = root["outbounds"][0].as_object().unwrap();
    assert_eq!(proxy["protocol"].as_str(), Some("hysteria"));
    assert_eq!(proxy["settings"]["version"].as_i64(), Some(2));
    assert_eq!(
        proxy["streamSettings"]["hysteriaSettings"]["auth"].as_str(),
        Some("secret_auth_pass")
    );
    assert_eq!(
        proxy["streamSettings"]["finalmask"]["udp"][0]["type"].as_str(),
        Some("salamander")
    );
    assert_eq!(
        proxy["streamSettings"]["finalmask"]["udp"][1]["type"].as_str(),
        Some("udphop")
    );
}
