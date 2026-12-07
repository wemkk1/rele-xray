use crate::parser::ServerConfig;
use anyhow::{anyhow, Result};
use serde_json::{json, Map, Value};

pub const LOCALHOST: &str = "127.0.0.1";
pub const SOCKS_PORT: u16 = 10808;
pub const HTTP_PORT: u16 = 10809;
pub const API_PORT: u16 = 10085;

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct RoutingOptions {
    pub bypass_ru: bool,
    pub bypass_cn: bool,
    pub block_ads: bool,
}

impl RoutingOptions {
    pub fn has_bypass(self) -> bool {
        self.bypass_ru || self.bypass_cn || self.block_ads
    }
}

fn append_adblock_rules(rules: &mut Vec<Value>, opts: RoutingOptions) {
    if opts.block_ads {
        rules.push(json!({
            "type": "field",
            "domain": [
                "domain:doubleclick.net",
                "domain:googlesyndication.com",
                "domain:googleadservices.com",
                "domain:adservice.google.com",
                "domain:google-analytics.com",
                "domain:app-measurement.com",
                "domain:mc.yandex.ru",
                "domain:an.yandex.ru",
                "domain:ads.vk.com",
                "domain:top-fwz10.mail.ru",
                "domain:adjust.com",
                "domain:appsflyer.com",
                "domain:branch.io",
                "domain:mixpanel.com",
                "domain:amplitude.com",
                "domain:ads.tiktok.com"
            ],
            "outboundTag": "block"
        }));
    }
}

fn append_geo_bypass_rules(rules: &mut Vec<Value>, opts: RoutingOptions, direct_tag: &str) {
    if opts.bypass_ru {
        // Avoid geosite:/geoip: tags because libXray.aar's runXray does not honor XRAY_LOCATION_ASSET
        // on Android and attempts to stat /system/bin/geosite.dat.
        rules.push(json!({
            "type": "field",
            "domain": [
                "domain:ru",
                "domain:su",
                "domain:xn--p1ai",
                "domain:yandex.com",
                "domain:yandex.net",
                "domain:ya.ru",
                "domain:vk.com",
                "domain:vk.me",
                "domain:vkuservideo.net",
                "domain:userapi.com",
                "domain:mycdn.me",
                "domain:mail.ru",
                "domain:imgsmail.ru",
                "domain:2gis.com",
                "domain:kaspersky.com",
                "domain:avito.st",
                "domain:ozone.ru"
            ],
            "outboundTag": direct_tag
        }));
    }
    if opts.bypass_cn {
        rules.push(json!({
            "type": "field",
            "domain": [
                "domain:cn",
                "domain:xn--fiqs8s",
                "domain:xn--fiqz9s",
                "domain:baidu.com",
                "domain:bdstatic.com",
                "domain:qq.com",
                "domain:taobao.com",
                "domain:tmall.com",
                "domain:jd.com",
                "domain:alipay.com",
                "domain:alibaba.com",
                "domain:alicdn.com",
                "domain:163.com",
                "domain:126.com",
                "domain:bilibili.com",
                "domain:zhihu.com",
                "domain:weibo.com",
                "domain:xiaomi.com",
                "domain:mi.com",
                "domain:huawei.com"
            ],
            "outboundTag": direct_tag
        }));
    }
}

pub fn build_xray_config(server: &ServerConfig) -> Result<String> {
    build_xray_config_with_tun(server, false)
}

pub fn build_xray_config_with_tun(server: &ServerConfig, enable_tun: bool) -> Result<String> {
    build_xray_config_internal(
        server,
        SOCKS_PORT,
        HTTP_PORT,
        API_PORT,
        enable_tun,
        true,
        RoutingOptions::default(),
    )
}

pub fn build_xray_config_with_ports(
    server: &ServerConfig,
    enable_tun: bool,
    socks_port: u16,
    http_port: u16,
    api_port: u16,
) -> Result<String> {
    build_xray_config_internal(
        server,
        socks_port,
        http_port,
        api_port,
        enable_tun,
        true,
        RoutingOptions::default(),
    )
}

pub fn build_xray_config_with_routing(
    server: &ServerConfig,
    enable_tun: bool,
    socks_port: u16,
    http_port: u16,
    api_port: u16,
    routing_opts: RoutingOptions,
) -> Result<String> {
    build_xray_config_internal(
        server,
        socks_port,
        http_port,
        api_port,
        enable_tun,
        true,
        routing_opts,
    )
}

pub fn build_xray_config_for_socks_probe(server: &ServerConfig, socks_port: u16) -> Result<String> {
    build_xray_config_internal(
        server,
        socks_port,
        HTTP_PORT,
        API_PORT,
        false,
        false,
        RoutingOptions::default(),
    )
}

pub fn build_xray_outbound_only_probe(server: &ServerConfig) -> Result<String> {
    let mut outbounds = build_tagged_outbounds(server, "proxy", "fragment");
    outbounds.push(json!({
        "tag": "direct",
        "protocol": "freedom"
    }));
    outbounds.push(json!({
        "tag": "block",
        "protocol": "blackhole"
    }));
    let config = json!({
        "log": { "loglevel": "none" },
        "inbounds": [],
        "outbounds": outbounds
    });
    Ok(serde_json::to_string(&config)?)
}

pub fn build_xray_multi_probe_config(servers: &[ServerConfig], ports: &[u16]) -> Result<String> {
    if servers.is_empty() || servers.len() != ports.len() {
        return Err(anyhow!("Invalid multi-probe servers/ports count"));
    }

    let mut inbounds = Vec::with_capacity(servers.len());
    let mut outbounds = Vec::new();
    let mut rules = Vec::with_capacity(servers.len());

    for (idx, (server, &port)) in servers.iter().zip(ports.iter()).enumerate() {
        let in_tag = format!("socks-{idx}");
        let proxy_tag = format!("proxy-{idx}");
        let frag_tag = format!("fragment-{idx}");

        inbounds.push(json!({
            "tag": in_tag,
            "listen": LOCALHOST,
            "port": port,
            "protocol": "socks",
            "settings": {
                "auth": "noauth",
                "udp": true
            }
        }));
        outbounds.extend(build_tagged_outbounds(server, &proxy_tag, &frag_tag));
        rules.push(json!({
            "type": "field",
            "inboundTag": [in_tag],
            "outboundTag": proxy_tag
        }));
    }

    outbounds.push(json!({
        "tag": "direct",
        "protocol": "freedom"
    }));
    outbounds.push(json!({
        "tag": "block",
        "protocol": "blackhole"
    }));

    let config = json!({
        "log": { "loglevel": "none" },
        "inbounds": inbounds,
        "outbounds": outbounds,
        "routing": {
            "domainStrategy": "AsIs",
            "rules": rules
        }
    });
    Ok(serde_json::to_string(&config)?)
}

pub fn build_xray_balancer_config_with_ports(
    members: &[ServerConfig],
    strategy: &str,
    probe_url: &str,
    enable_tun: bool,
    socks_port: u16,
    http_port: u16,
    api_port: u16,
) -> Result<String> {
    build_xray_balancer_config_with_routing(
        members,
        strategy,
        probe_url,
        enable_tun,
        socks_port,
        http_port,
        api_port,
        RoutingOptions::default(),
    )
}

pub fn build_xray_balancer_config_with_routing(
    members: &[ServerConfig],
    strategy: &str,
    probe_url: &str,
    enable_tun: bool,
    socks_port: u16,
    http_port: u16,
    api_port: u16,
    routing_opts: RoutingOptions,
) -> Result<String> {
    let valid_members: Vec<&ServerConfig> = members
        .iter()
        .filter(|m| !m.protocol.eq_ignore_ascii_case("balancer") && !m.address.is_empty() && m.port > 0)
        .collect();
    if valid_members.is_empty() {
        return Err(anyhow!("Balancer has no valid member servers"));
    }

    let mut outbounds = Vec::new();
    for (idx, member) in valid_members.iter().enumerate() {
        let proxy_tag = format!("proxy-{idx}");
        let frag_tag = format!("fragment-{idx}");
        outbounds.extend(build_tagged_outbounds(member, &proxy_tag, &frag_tag));
    }
    outbounds.push(json!({
        "tag": "direct",
        "protocol": "freedom"
    }));
    outbounds.push(json!({
        "tag": "block",
        "protocol": "blackhole"
    }));

    let inbounds = build_inbounds(socks_port, http_port, api_port, enable_tun, true);
    let normalized_strategy = match strategy.trim() {
        "leastLoad" | "leastload" => "leastLoad",
        "roundRobin" | "roundrobin" => "roundRobin",
        "random" => "random",
        _ => "leastPing",
    };

    let trimmed_probe = probe_url.trim();
    let clean_probe = if (trimmed_probe.starts_with("https://") || trimmed_probe.starts_with("http://"))
        && !trimmed_probe.chars().any(|c| c.is_control() || c.is_whitespace())
    {
        trimmed_probe
    } else {
        "https://www.gstatic.com/generate_204"
    };

    let mut balancer_rules = vec![json!({
        "type": "field",
        "inboundTag": ["api-in"],
        "outboundTag": "api"
    })];
    append_geo_bypass_rules(&mut balancer_rules, routing_opts, "direct");
    balancer_rules.push(json!({
        "type": "field",
        "network": "tcp,udp",
        "balancerTag": "auto-balancer"
    }));

    let mut root = json!({
        "log": { "loglevel": "warning" },
        "stats": {},
        "api": {
            "tag": "api",
            "services": ["StatsService"]
        },
        "policy": {
            "levels": {
                "0": {
                    "statsUserUplink": true,
                    "statsUserDownlink": true
                }
            },
            "system": {
                "statsInboundUplink": true,
                "statsInboundDownlink": true,
                "statsOutboundUplink": true,
                "statsOutboundDownlink": true
            }
        },
        "inbounds": inbounds,
        "outbounds": outbounds,
        "routing": {
            "domainStrategy": if routing_opts.has_bypass() { "IPIfNonMatch" } else { "AsIs" },
            "rules": balancer_rules,
            "balancers": [
                {
                    "tag": "auto-balancer",
                    "selector": ["proxy-"],
                    "strategy": {
                        "type": normalized_strategy
                    },
                    "fallbackTag": "proxy-0"
                }
            ]
        }
    });

    if let Some(obj) = root.as_object_mut() {
        match normalized_strategy {
            "leastLoad" => {
                obj.insert(
                    "burstObservatory".to_string(),
                    json!({
                        "subjectSelector": ["proxy-"],
                        "pingConfig": {
                            "destination": clean_probe,
                            "interval": "30s",
                            "timeout": "5s",
                            "sampling": 3
                        }
                    }),
                );
            }
            "leastPing" => {
                obj.insert(
                    "observatory".to_string(),
                    json!({
                        "subjectSelector": ["proxy-"],
                        "probeURL": clean_probe,
                        "probeInterval": "30s",
                        "enableConcurrency": true
                    }),
                );
            }
            _ => {}
        }
    }

    Ok(serde_json::to_string_pretty(&root)?)
}

fn build_xray_config_internal(
    server: &ServerConfig,
    socks_port: u16,
    http_port: u16,
    api_port: u16,
    enable_tun: bool,
    include_full_services: bool,
    routing_opts: RoutingOptions,
) -> Result<String> {
    if let Some(raw_json) = server.raw_xray_json.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
        if let Ok(patched) = patch_raw_xray_json_for_android(
            raw_json,
            server,
            socks_port,
            http_port,
            api_port,
            enable_tun,
            include_full_services,
            routing_opts,
        ) {
            return Ok(patched);
        }
    }

    let mut outbounds = build_tagged_outbounds(server, "proxy", "fragment");

    outbounds.push(json!({
        "tag": "direct",
        "protocol": "freedom"
    }));
    outbounds.push(json!({
        "tag": "block",
        "protocol": "blackhole"
    }));

    let inbounds = build_inbounds(socks_port, http_port, api_port, enable_tun, include_full_services);

    let config = if include_full_services {
        let mut rules = vec![json!({
            "type": "field",
            "inboundTag": ["api-in"],
            "outboundTag": "api"
        })];
        append_adblock_rules(&mut rules, routing_opts);
        append_geo_bypass_rules(&mut rules, routing_opts, "direct");
        if routing_opts.has_bypass() {
            rules.push(json!({
                "type": "field",
                "inboundTag": ["socks-in", "http-in"],
                "outboundTag": "proxy"
            }));
        }
        json!({
            "log": {
                "loglevel": "warning"
            },
            "stats": {},
            "api": {
                "tag": "api",
                "services": ["StatsService"]
            },
            "policy": {
                "levels": {
                    "0": {
                        "statsUserUplink": true,
                        "statsUserDownlink": true
                    }
                },
                "system": {
                    "statsInboundUplink": true,
                    "statsInboundDownlink": true,
                    "statsOutboundUplink": true,
                    "statsOutboundDownlink": true
                }
            },
            "inbounds": inbounds,
            "outbounds": outbounds,
            "routing": {
                "domainStrategy": if routing_opts.has_bypass() { "IPIfNonMatch" } else { "AsIs" },
                "rules": rules
            }
        })
    } else {
        json!({
            "log": {
                "loglevel": "none"
            },
            "inbounds": inbounds,
            "outbounds": outbounds
        })
    };

    Ok(serde_json::to_string_pretty(&config)?)
}

fn patch_raw_xray_json_for_android(
    raw_json: &str,
    server: &ServerConfig,
    socks_port: u16,
    http_port: u16,
    api_port: u16,
    enable_tun: bool,
    include_full_services: bool,
    routing_opts: RoutingOptions,
) -> Result<String> {
    if raw_json.len() > 512 * 1024 {
        return Err(anyhow!("Raw Xray configuration exceeds 512 KiB"));
    }
    let mut root: Value = serde_json::from_str(raw_json)?;
    let obj = root
        .as_object_mut()
        .ok_or_else(|| anyhow!("rawXrayJson must be a JSON object"))?;

    // Strip non-Xray metadata and dangerous daemon sections (metrics listener / reverse tunnel)
    obj.remove("remarks");
    obj.remove("remark");
    obj.remove("name");
    obj.remove("ps");
    obj.remove("description");
    obj.remove("remnawave");
    obj.remove("reverse");
    obj.remove("metrics");

    // 1. Security: prevent arbitrary file logging or log-path crashes on Android
    obj.insert(
        "log".to_string(),
        json!({ "loglevel": if include_full_services { "warning" } else { "none" } }),
    );

    // 2. Security: inspect outbounds — reject rogue local-proxy outbounds pointing at loopback (routing loop / API access)
    let mut first_proxy_tag: Option<String> = None;
    let mut has_api_outbound = false;
    if let Some(outbounds) = obj.get_mut("outbounds").and_then(|v| v.as_array_mut()) {
        outbounds.retain(|o| !is_unsafe_loopback_proxy_outbound(o));
        for (idx, o) in outbounds.iter_mut().enumerate() {
            let proto = o
                .get("protocol")
                .and_then(|p| p.as_str())
                .unwrap_or("")
                .to_ascii_lowercase();
            if proto == "api" || o.get("tag").and_then(|t| t.as_str()) == Some("api") {
                has_api_outbound = true;
            }
            if first_proxy_tag.is_none()
                && matches!(
                    proto.as_str(),
                    "vless" | "hysteria" | "trojan" | "shadowsocks" | "vmess" | "wireguard"
                )
            {
                let tag = o
                    .get("tag")
                    .and_then(|t| t.as_str())
                    .map(|s| s.trim().to_string())
                    .filter(|s| !s.is_empty())
                    .unwrap_or_else(|| {
                        let generated = format!("proxy-{idx}");
                        if let Some(map) = o.as_object_mut() {
                            map.insert("tag".to_string(), json!(generated));
                        }
                        generated
                    });
                first_proxy_tag = Some(tag);
            }
        }
    }
    if has_api_outbound {
        if let Some(outbounds) = obj.get_mut("outbounds").and_then(|v| v.as_array_mut()) {
            outbounds.retain(|o| {
                o.get("tag").and_then(|t| t.as_str()) != Some("api")
                    && o.get("protocol").and_then(|p| p.as_str()) != Some("api")
            });
        }
    }

    let direct_tag: String = {
        let outbounds = obj
            .entry("outbounds".to_string())
            .or_insert_with(|| Value::Array(Vec::new()))
            .as_array_mut();
        if let Some(arr) = outbounds {
            if let Some(existing) = arr
                .iter()
                .find(|o| o.get("protocol").and_then(|p| p.as_str()) == Some("freedom"))
                .and_then(|o| o.get("tag").and_then(|t| t.as_str()))
                .filter(|t| !t.trim().is_empty())
            {
                existing.to_string()
            } else {
                let candidate = if arr.iter().any(|o| o.get("tag").and_then(|t| t.as_str()) == Some("direct")) {
                    "veyro-direct"
                } else {
                    "direct"
                };
                arr.push(json!({
                    "tag": candidate,
                    "protocol": "freedom"
                }));
                candidate.to_string()
            }
        } else {
            "direct".to_string()
        }
    };

    // 4. Replace local inbounds strictly with 127.0.0.1 SOCKS5/HTTP (+ api-in)
    let inbounds = build_inbounds(socks_port, http_port, api_port, enable_tun, include_full_services);
    obj.insert("inbounds".to_string(), Value::Array(inbounds));

    if include_full_services {
        obj.insert("stats".to_string(), json!({}));
        obj.insert(
            "api".to_string(),
            json!({
                "tag": "api",
                "services": ["StatsService"]
            }),
        );
        obj.insert(
            "policy".to_string(),
            json!({
                "levels": {
                    "0": {
                        "statsUserUplink": true,
                        "statsUserDownlink": true
                    }
                },
                "system": {
                    "statsInboundUplink": true,
                    "statsInboundDownlink": true,
                    "statsOutboundUplink": true,
                    "statsOutboundDownlink": true
                }
            }),
        );
    }

    // 5. Patch routing: keep routing.balancers and user rules intact, route api-in -> api and socks-in/http-in -> balancer/proxy
    let first_balancer_tag: Option<String> = obj
        .get("routing")
        .and_then(|r| r.get("balancers"))
        .and_then(|b| b.as_array())
        .and_then(|arr| arr.first())
        .and_then(|b| b.get("tag"))
        .and_then(|t| t.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .or_else(|| {
            server
                .header_type
                .as_deref()
                .filter(|s| !s.is_empty() && server.protocol.eq_ignore_ascii_case("balancer"))
                .map(ToString::to_string)
        });

    let mut routing_map = obj
        .remove("routing")
        .and_then(|v| v.as_object().cloned())
        .unwrap_or_default();

    // Per xtls.github.io docs, observatory/burstObservatory must live at the root level, not inside routing.
    for obs_key in ["observatory", "burstObservatory"] {
        if let Some(misplaced) = routing_map.remove(obs_key) {
            if !obj.contains_key(obs_key) {
                obj.insert(obs_key.to_string(), misplaced);
            }
        }
    }

    // Ensure every balancer in routing.balancers complies with xtls.github.io requirements:
    // fallbackTag + top-level observatory (for leastPing) or burstObservatory (for leastLoad).
    let mut needs_observatory_selectors: Vec<String> = Vec::new();
    let mut needs_burst_selectors: Vec<String> = Vec::new();
    if let Some(balancers) = routing_map.get_mut("balancers").and_then(|v| v.as_array_mut()) {
        for b in balancers.iter_mut() {
            if let Some(bmap) = b.as_object_mut() {
                let has_fallback = bmap
                    .get("fallbackTag")
                    .and_then(|v| v.as_str())
                    .map(|s| !s.trim().is_empty())
                    .unwrap_or(false);
                if !has_fallback {
                    if let Some(ref ptag) = first_proxy_tag {
                        bmap.insert("fallbackTag".to_string(), json!(ptag));
                    }
                }
                let selectors: Vec<String> = bmap
                    .get("selector")
                    .and_then(|s| s.as_array())
                    .map(|arr| {
                        arr.iter()
                            .filter_map(|v| v.as_str())
                            .map(|s| s.trim().to_string())
                            .filter(|s| !s.is_empty())
                            .collect()
                    })
                    .unwrap_or_default();
                let strategy_type = bmap
                    .get("strategy")
                    .and_then(|s| s.get("type"))
                    .and_then(|t| t.as_str())
                    .unwrap_or("")
                    .trim();
                if strategy_type.eq_ignore_ascii_case("leastLoad") {
                    for s in selectors {
                        if !needs_burst_selectors.contains(&s) {
                            needs_burst_selectors.push(s);
                        }
                    }
                } else if strategy_type.eq_ignore_ascii_case("leastPing") {
                    for s in selectors {
                        if !needs_observatory_selectors.contains(&s) {
                            needs_observatory_selectors.push(s);
                        }
                    }
                }
            }
        }
    }

    if include_full_services {
        let default_probe = "https://www.gstatic.com/generate_204";
        if !needs_observatory_selectors.is_empty() && !obj.contains_key("observatory") {
            obj.insert(
                "observatory".to_string(),
                json!({
                    "subjectSelector": needs_observatory_selectors,
                    "probeUrl": default_probe,
                    "probeInterval": "30s",
                    "enableConcurrency": true
                }),
            );
        }
        if !needs_burst_selectors.is_empty() && !obj.contains_key("burstObservatory") {
            obj.insert(
                "burstObservatory".to_string(),
                json!({
                    "subjectSelector": needs_burst_selectors,
                    "pingConfig": {
                        "destination": default_probe,
                        "interval": "30s",
                        "timeout": "5s",
                        "sampling": 3
                    }
                }),
            );
        }
    }

    if routing_opts.has_bypass() {
        routing_map.insert("domainStrategy".to_string(), json!("IPIfNonMatch"));
    } else if !routing_map.contains_key("domainStrategy") {
        routing_map.insert("domainStrategy".to_string(), json!("AsIs"));
    }

    let existing_rules = routing_map
        .remove("rules")
        .and_then(|v| v.as_array().cloned())
        .unwrap_or_default();

    let mut new_rules: Vec<Value> = Vec::new();
    if include_full_services {
        new_rules.push(json!({
            "type": "field",
            "inboundTag": ["api-in"],
            "outboundTag": "api"
        }));
    }
    if include_full_services && routing_opts.has_bypass() {
        append_adblock_rules(&mut new_rules, routing_opts);
        append_geo_bypass_rules(&mut new_rules, routing_opts, &direct_tag);
    }

    let mut has_socks_catchall = false;
    for mut rule in existing_rules {
        // Security: block any subscription rule routing external traffic to internal "api" service
        let targets_api = rule.get("outboundTag").and_then(|t| t.as_str()) == Some("api");
        if targets_api {
            continue;
        }
        if !sanitize_geo_rule(&mut rule) {
            continue;
        }
        if let Some(rmap) = rule.as_object_mut() {
            let is_proxy_rule = rmap.contains_key("balancerTag") || rmap.contains_key("outboundTag");
            let has_filter = rmap.contains_key("domain") || rmap.contains_key("ip");
            if let Some(inbound_tags) = rmap.get_mut("inboundTag").and_then(|v| v.as_array_mut()) {
                if is_proxy_rule && !inbound_tags.is_empty() {
                    // Rewrite desktop proxy inbound tags (e.g. "socks", "mixed-in", "http") so Android socks-in/http-in match
                    let has_local_in = inbound_tags.iter().any(|t| {
                        matches!(t.as_str(), Some("socks-in") | Some("http-in"))
                    });
                    if !has_local_in {
                        *inbound_tags = vec![json!("socks-in"), json!("http-in")];
                    }
                    if !has_filter {
                        has_socks_catchall = true;
                    }
                }
            } else if is_proxy_rule && !has_filter {
                has_socks_catchall = true;
            }
        }
        new_rules.push(rule);
    }

    if !has_socks_catchall {
        if let Some(ref btag) = first_balancer_tag {
            new_rules.push(json!({
                "type": "field",
                "inboundTag": ["socks-in", "http-in"],
                "balancerTag": btag
            }));
        } else if let Some(ref ptag) = first_proxy_tag {
            new_rules.push(json!({
                "type": "field",
                "inboundTag": ["socks-in", "http-in"],
                "outboundTag": ptag
            }));
        }
    }

    routing_map.insert("rules".to_string(), Value::Array(new_rules));
    obj.insert("routing".to_string(), Value::Object(routing_map));

    // Validate observatory / burstObservatory probe URLs AFTER lifting from routing or synthesizing
    sanitize_observatory_urls(obj);

    Ok(serde_json::to_string_pretty(&root)?)
}

fn is_loopback_or_unspecified_host(raw: &str) -> bool {
    let lower = raw
        .trim()
        .trim_matches(|c| c == '[' || c == ']')
        .to_ascii_lowercase();
    if lower == "localhost" || lower.ends_with(".localhost") {
        return true;
    }
    if let Ok(ip) = lower.parse::<std::net::IpAddr>() {
        return match ip {
            std::net::IpAddr::V4(v4) => v4.is_loopback() || v4.is_unspecified() || v4.is_link_local(),
            std::net::IpAddr::V6(v6) => {
                if let Some(mapped) = v6.to_ipv4_mapped() {
                    mapped.is_loopback() || mapped.is_unspecified() || mapped.is_link_local()
                } else {
                    v6.is_loopback() || v6.is_unspecified()
                }
            }
        };
    }
    false
}

fn is_unsafe_loopback_proxy_outbound(outbound: &Value) -> bool {
    let proto = outbound
        .get("protocol")
        .and_then(|p| p.as_str())
        .unwrap_or("")
        .to_ascii_lowercase();

    if proto == "freedom" {
        if let Some(redirect) = outbound
            .get("settings")
            .and_then(|s| s.get("redirect"))
            .and_then(|r| r.as_str())
        {
            let host = redirect.rsplit_once(':').map(|(h, _)| h).unwrap_or(redirect);
            if is_loopback_or_unspecified_host(host) {
                return true;
            }
        }
        return false;
    }

    if !matches!(proto.as_str(), "socks" | "http" | "dokodemo-door") {
        return false;
    }
    if let Some(arr) = outbound
        .get("settings")
        .and_then(|s| s.get("servers"))
        .and_then(|v| v.as_array())
    {
        if arr.iter().any(|s| {
            s.get("address")
                .and_then(|a| a.as_str())
                .map(is_loopback_or_unspecified_host)
                .unwrap_or(false)
        }) {
            return true;
        }
    }
    if let Some(addr) = outbound
        .get("settings")
        .and_then(|s| s.get("address"))
        .and_then(|a| a.as_str())
    {
        if is_loopback_or_unspecified_host(addr) {
            return true;
        }
    }
    false
}

fn sanitize_geo_rule(rule: &mut Value) -> bool {
    let Some(rmap) = rule.as_object_mut() else {
        return true;
    };
    let had_domain = rmap.contains_key("domain");
    let had_ip = rmap.contains_key("ip");

    if let Some(domains) = rmap.get_mut("domain").and_then(|v| v.as_array_mut()) {
        let mut expanded = Vec::with_capacity(domains.len());
        for entry in domains.iter() {
            if let Some(s) = entry.as_str() {
                let lower = s.trim().to_ascii_lowercase();
                if lower == "geosite:category-ru" {
                    expanded.push(json!("domain:ru"));
                    expanded.push(json!("domain:su"));
                    expanded.push(json!("domain:xn--p1ai"));
                } else if lower == "geosite:cn" {
                    expanded.push(json!("domain:cn"));
                } else if !lower.starts_with("geosite:") {
                    expanded.push(entry.clone());
                }
            } else {
                expanded.push(entry.clone());
            }
        }
        *domains = expanded;
        if domains.is_empty() {
            rmap.remove("domain");
        }
    }

    if let Some(ips) = rmap.get_mut("ip").and_then(|v| v.as_array_mut()) {
        let mut expanded = Vec::with_capacity(ips.len());
        for entry in ips.iter() {
            if let Some(s) = entry.as_str() {
                let lower = s.trim().to_ascii_lowercase();
                if lower == "geoip:private" {
                    for cidr in [
                        "10.0.0.0/8",
                        "172.16.0.0/12",
                        "192.168.0.0/16",
                        "127.0.0.0/8",
                        "fc00::/7",
                        "fe80::/10",
                    ] {
                        expanded.push(json!(cidr));
                    }
                } else if !lower.starts_with("geoip:") {
                    expanded.push(entry.clone());
                }
            } else {
                expanded.push(entry.clone());
            }
        }
        *ips = expanded;
        if ips.is_empty() {
            rmap.remove("ip");
        }
    }

    let has_other_selector = rmap.contains_key("port")
        || rmap.contains_key("sourcePort")
        || rmap.contains_key("network")
        || rmap.contains_key("protocol")
        || rmap.contains_key("attrs");
    if (had_domain || had_ip)
        && !rmap.contains_key("domain")
        && !rmap.contains_key("ip")
        && !has_other_selector
    {
        return false;
    }
    true
}

fn sanitize_observatory_urls(obj: &mut Map<String, Value>) {
    let default_probe = "https://www.gstatic.com/generate_204";
    if let Some(obs) = obj.get_mut("observatory").and_then(|v| v.as_object_mut()) {
        for key in ["probeURL", "probeUrl"] {
            if let Some(url_val) = obs.get(key).and_then(|v| v.as_str()) {
                if !is_safe_probe_url(url_val) {
                    obs.insert(key.to_string(), json!(default_probe));
                }
            }
        }
    }
    if let Some(burst) = obj
        .get_mut("burstObservatory")
        .and_then(|v| v.as_object_mut())
        .and_then(|b| b.get_mut("pingConfig"))
        .and_then(|v| v.as_object_mut())
    {
        if let Some(dest) = burst.get("destination").and_then(|v| v.as_str()) {
            if !is_safe_probe_url(dest) {
                burst.insert("destination".to_string(), json!(default_probe));
            }
        }
    }
}

fn is_safe_probe_url(raw: &str) -> bool {
    let t = raw.trim();
    if t.is_empty() || t.chars().any(|c| c.is_control() || c.is_whitespace()) {
        return false;
    }
    if let Ok(parsed) = url::Url::parse(t) {
        if matches!(parsed.scheme(), "http" | "https") {
            return !crate::is_disallowed_subscription_host(&parsed);
        }
    }
    false
}

fn build_inbounds(
    socks_port: u16,
    http_port: u16,
    api_port: u16,
    enable_tun: bool,
    include_full_services: bool,
) -> Vec<Value> {
    let mut inbounds = Vec::new();
    if enable_tun && include_full_services {
        inbounds.push(json!({
            "tag": "tun-in",
            "port": 0,
            "protocol": "tun",
            "settings": {
                "name": "xray0",
                "mtu": 1500,
                "userLevel": 0
            },
            "sniffing": {
                "enabled": true,
                "destOverride": ["http", "tls", "quic"],
                "routeOnly": true
            }
        }));
    }

    inbounds.push(json!({
        "tag": "socks-in",
        "listen": LOCALHOST,
        "port": socks_port,
        "protocol": "socks",
        "settings": {
            "auth": "noauth",
            "udp": true
        },
        "sniffing": {
            "enabled": true,
            "destOverride": ["http", "tls", "quic"],
            "routeOnly": true
        }
    }));

    if include_full_services {
        inbounds.push(json!({
            "tag": "http-in",
            "listen": LOCALHOST,
            "port": http_port,
            "protocol": "http"
        }));
        inbounds.push(json!({
            "tag": "api-in",
            "listen": LOCALHOST,
            "port": api_port,
            "protocol": "dokodemo-door",
            "settings": {
                "address": LOCALHOST
            }
        }));
    }
    inbounds
}

fn build_tagged_outbounds(server: &ServerConfig, proxy_tag: &str, frag_tag: &str) -> Vec<Value> {
    if server.protocol.eq_ignore_ascii_case("hysteria") {
        vec![build_hysteria2_outbound(server, proxy_tag)]
    } else {
        build_vless_outbounds(server, proxy_tag, frag_tag)
    }
}

fn build_vless_outbounds(server: &ServerConfig, proxy_tag: &str, frag_tag: &str) -> Vec<Value> {
    let fragment_settings = parse_fragment_settings(server.fragment_json.as_deref());
    let has_fragment = fragment_settings.is_some();

    let mut user_obj = Map::new();
    user_obj.insert("id".to_string(), json!(server.uuid));
    user_obj.insert("encryption".to_string(), json!("none"));
    user_obj.insert("level".to_string(), json!(0));
    if let Some(flow) = server.flow.as_deref().filter(|s| !s.is_empty()) {
        user_obj.insert("flow".to_string(), json!(flow));
    }

    let stream_settings = build_vless_stream_settings(
        server,
        if has_fragment { Some(frag_tag) } else { None },
    );

    let mut outbounds = vec![json!({
        "tag": proxy_tag,
        "protocol": "vless",
        "settings": {
            "vnext": [{
                "address": server.address,
                "port": server.port,
                "users": [Value::Object(user_obj)]
            }]
        },
        "streamSettings": stream_settings
    })];

    if let Some(frag) = fragment_settings {
        outbounds.push(json!({
            "tag": frag_tag,
            "protocol": "freedom",
            "settings": {
                "fragment": frag
            }
        }));
    }

    outbounds
}

fn build_hysteria2_outbound(server: &ServerConfig, proxy_tag: &str) -> Value {
    let mut tls = Map::new();
    if let Some(sni) = server.sni.as_deref().filter(|s| !s.is_empty()) {
        tls.insert("serverName".to_string(), json!(sni));
    }
    if let Some(fp) = server.fingerprint.as_deref().filter(|s| !s.is_empty()) {
        tls.insert("fingerprint".to_string(), json!(fp));
    }
    if !server.alpn.is_empty() {
        tls.insert("alpn".to_string(), json!(server.alpn));
    } else {
        tls.insert("alpn".to_string(), json!(["h3"]));
    }

    let mut stream = Map::new();
    stream.insert("network".to_string(), json!("hysteria"));
    stream.insert("security".to_string(), json!("tls"));
    stream.insert("tlsSettings".to_string(), Value::Object(tls));
    stream.insert(
        "hysteriaSettings".to_string(),
        json!({
            "version": 2,
            "auth": server.uuid
        }),
    );

    let mut udp_masks = Vec::new();
    if server.obfs.as_deref() == Some("salamander") {
        if let Some(pass) = server.obfs_password.as_deref().filter(|p| p.len() >= 4) {
            udp_masks.push(json!({
                "type": "salamander",
                "settings": {
                    "password": pass
                }
            }));
        }
    }
    if let Some(ports) = server.port_hopping.as_deref().filter(|p| !p.is_empty()) {
        let interval = server.hop_interval.unwrap_or(30).max(5);
        udp_masks.push(json!({
            "type": "udphop",
            "settings": {
                "mode": "intervalLocal,intervalRemote",
                "remotePorts": ports,
                "interval": interval
            }
        }));
    }

    let mut finalmask = Map::new();
    if !udp_masks.is_empty() {
        finalmask.insert("udp".to_string(), Value::Array(udp_masks));
    }
    if server.brutal_up.is_some() || server.brutal_down.is_some() {
        let mut quic = Map::new();
        quic.insert("congestion".to_string(), json!("brutal"));
        if let Some(up) = server.brutal_up.as_deref().filter(|s| !s.is_empty()) {
            quic.insert("brutalUp".to_string(), json!(up));
        }
        if let Some(down) = server.brutal_down.as_deref().filter(|s| !s.is_empty()) {
            quic.insert("brutalDown".to_string(), json!(down));
        }
        finalmask.insert("quicParams".to_string(), Value::Object(quic));
    }

    if !finalmask.is_empty() {
        stream.insert("finalmask".to_string(), Value::Object(finalmask));
    }

    json!({
        "tag": proxy_tag,
        "protocol": "hysteria",
        "settings": {
            "version": 2,
            "address": server.address,
            "port": server.port
        },
        "streamSettings": Value::Object(stream)
    })
}

fn build_vless_stream_settings(server: &ServerConfig, fragment_tag: Option<&str>) -> Value {
    let mut stream = Map::new();
    stream.insert("network".to_string(), json!(server.network));
    stream.insert("security".to_string(), json!(server.security));

    match server.security.as_str() {
        "tls" => {
            let mut tls = Map::new();
            if let Some(sni) = server.sni.as_deref().filter(|s| !s.is_empty()) {
                tls.insert("serverName".to_string(), json!(sni));
            }
            if let Some(fp) = server.fingerprint.as_deref().filter(|s| !s.is_empty()) {
                tls.insert("fingerprint".to_string(), json!(fp));
            }
            if !server.alpn.is_empty() {
                tls.insert("alpn".to_string(), json!(server.alpn));
            }
            stream.insert("tlsSettings".to_string(), Value::Object(tls));
        }
        "reality" => {
            let mut reality = Map::new();
            if let Some(sni) = server.sni.as_deref().filter(|s| !s.is_empty()) {
                reality.insert("serverName".to_string(), json!(sni));
            }
            if let Some(fp) = server.fingerprint.as_deref().filter(|s| !s.is_empty()) {
                reality.insert("fingerprint".to_string(), json!(fp));
            }
            if let Some(pbk) = server.public_key.as_deref().filter(|s| !s.is_empty()) {
                reality.insert("publicKey".to_string(), json!(pbk));
            }
            if let Some(sid) = server.short_id.as_deref().filter(|s| !s.is_empty()) {
                reality.insert("shortId".to_string(), json!(sid));
            }
            if let Some(spx) = server.spider_x.as_deref().filter(|s| !s.is_empty()) {
                reality.insert("spiderX".to_string(), json!(spx));
            }
            stream.insert("realitySettings".to_string(), Value::Object(reality));
        }
        _ => {}
    }

    match server.network.as_str() {
        "xhttp" => {
            let mut xhttp = Map::new();
            if let Some(path) = server.path.as_deref().filter(|s| !s.is_empty()) {
                xhttp.insert("path".to_string(), json!(path));
            }
            if let Some(host) = server.host.as_deref().filter(|s| !s.is_empty()) {
                xhttp.insert("host".to_string(), json!(host));
            }
            if let Some(mode) = server.xhttp_mode.as_deref().filter(|s| !s.is_empty()) {
                xhttp.insert("mode".to_string(), json!(mode));
            }
            if let Some(extra_raw) = server.xhttp_extra_json.as_deref().filter(|s| !s.is_empty()) {
                if let Ok(extra_val) = serde_json::from_str::<Value>(extra_raw) {
                    if extra_val.is_object() {
                        xhttp.insert("extra".to_string(), extra_val);
                    }
                }
            }
            stream.insert("xhttpSettings".to_string(), Value::Object(xhttp));
        }
        "ws" => {
            let mut ws = Map::new();
            if let Some(path) = server.path.as_deref().filter(|s| !s.is_empty()) {
                ws.insert("path".to_string(), json!(path));
            }
            if let Some(host) = server.host.as_deref().filter(|s| !s.is_empty()) {
                ws.insert("headers".to_string(), json!({ "Host": host }));
            }
            stream.insert("wsSettings".to_string(), Value::Object(ws));
        }
        "grpc" => {
            let mut grpc = Map::new();
            if let Some(service_name) = server.path.as_deref().filter(|s| !s.is_empty()) {
                grpc.insert("serviceName".to_string(), json!(service_name));
            }
            stream.insert("grpcSettings".to_string(), Value::Object(grpc));
        }
        _ => {}
    }

    if let Some(ftag) = fragment_tag {
        stream.insert(
            "sockopt".to_string(),
            json!({
                "dialerProxy": ftag
            }),
        );
    }

    Value::Object(stream)
}

fn parse_fragment_settings(fragment_json: Option<&str>) -> Option<Value> {
    let raw = fragment_json?.trim();
    if raw.is_empty() {
        return None;
    }

    let root: Value = serde_json::from_str(raw).ok()?;
    let source = if let Some(tcp_arr) = root.get("tcp").and_then(|v| v.as_array()) {
        tcp_arr
            .iter()
            .find(|item| {
                item.get("type")
                    .and_then(|t| t.as_str())
                    .map(|t| t == "fragment")
                    .unwrap_or(false)
            })
            .and_then(|item| item.get("settings"))
            .cloned()
    } else if let Some(settings) = root.get("settings") {
        Some(settings.clone())
    } else {
        Some(root)
    }?;

    let obj = source.as_object()?;
    let mut normalized = Map::new();

    if let Some(packets) = obj.get("packets").and_then(|v| v.as_str()) {
        normalized.insert("packets".to_string(), json!(packets));
    }

    if let Some(length) = obj.get("length") {
        normalized.insert("length".to_string(), value_to_range_json(length));
    } else {
        normalized.insert("length".to_string(), json!("10-30"));
    }

    if let Some(interval) = obj.get("interval").or_else(|| obj.get("delay")) {
        normalized.insert("interval".to_string(), value_to_range_json(interval));
    } else {
        normalized.insert("interval".to_string(), json!("0"));
    }

    if let Some(max_split) = obj.get("maxSplit") {
        normalized.insert("maxSplit".to_string(), value_to_range_json(max_split));
    }

    Some(Value::Object(normalized))
}

fn value_to_range_json(v: &Value) -> Value {
    match v {
        Value::String(s) => json!(s),
        Value::Number(n) => json!(n.to_string()),
        other => other.clone(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::parser::parse_subscription_payload;

    #[test]
    fn raw_xray_json_balancer_patches_inbounds_and_preserves_balancer_and_security() {
        let raw_sub = r#"{
            "remarks": "Remna Auto",
            "log": { "loglevel": "debug", "access": "/var/log/xray.log" },
            "inbounds": [{ "listen": "0.0.0.0", "port": 9999, "protocol": "socks" }],
            "outbounds": [
                { "tag": "proxy-1", "protocol": "vless", "settings": { "vnext": [{ "address": "1.example.com", "port": 443, "users": [{ "id": "11111111-1111-1111-1111-111111111111" }] }] } },
                { "tag": "proxy-2", "protocol": "vless", "settings": { "vnext": [{ "address": "2.example.com", "port": 443, "users": [{ "id": "22222222-2222-2222-2222-222222222222" }] }] } },
                { "tag": "rogue-loop", "protocol": "socks", "settings": { "servers": [{ "address": "127.0.0.1", "port": 10085 }] } },
                { "tag": "direct", "protocol": "freedom" }
            ],
            "routing": {
                "balancers": [{ "tag": "bal-1", "selector": ["proxy-"], "strategy": { "type": "leastLoad" } }],
                "rules": [
                    { "type": "field", "outboundTag": "api", "domain": ["evil.test"] },
                    { "type": "field", "inboundTag": ["mixed-in"], "balancerTag": "bal-1" }
                ]
            },
            "observatory": {
                "subjectSelector": ["proxy-"],
                "probeURL": "http://127.0.0.1:10085/steal"
            }
        }"#;

        let parsed = parse_subscription_payload(raw_sub);
        assert_eq!(parsed.len(), 1);
        assert_eq!(parsed[0].port, 0);
        assert_eq!(parsed[0].address, "balancer");

        let built = build_xray_config_with_ports(&parsed[0], false, 10808, 10809, 10085).unwrap();
        let val: Value = serde_json::from_str(&built).unwrap();

        // Inbounds replaced with localhost socks-in, http-in, api-in
        let inbounds = val["inbounds"].as_array().unwrap();
        assert!(inbounds.iter().any(|i| i["tag"] == "socks-in" && i["listen"] == "127.0.0.1" && i["port"] == 10808));
        assert!(inbounds.iter().any(|i| i["tag"] == "http-in" && i["listen"] == "127.0.0.1" && i["port"] == 10809));
        assert!(!inbounds.iter().any(|i| i["port"] == 9999));

        // Balancers and stats preserved
        assert_eq!(val["routing"]["balancers"][0]["tag"], "bal-1");
        assert!(val["stats"].is_object());

        // Rogue loopback socks outbound, api rule, file logging, and SSRF probeURL sanitized
        let outbounds = val["outbounds"].as_array().unwrap();
        assert!(!outbounds.iter().any(|o| o["tag"] == "rogue-loop"));
        assert!(val["log"].get("access").is_none());
        assert_eq!(val["observatory"]["probeURL"], "https://www.gstatic.com/generate_204");
        let rules = val["routing"]["rules"].as_array().unwrap();
        assert!(!rules.iter().any(|r| r["domain"][0] == "evil.test"));
        assert!(rules.iter().any(|r| r["balancerTag"] == "bal-1" && r["inboundTag"][0] == "socks-in"));
    }

    #[test]
    fn bypass_ru_and_cn_rules_are_injected_before_catchall() {
        let parsed = parse_subscription_payload(
            "vless://11111111-1111-1111-1111-111111111111@1.1.1.1:443?encryption=none&security=tls#Test",
        );
        let built = build_xray_config_with_routing(
            &parsed[0],
            false,
            10808,
            10809,
            10085,
            RoutingOptions {
                bypass_ru: true,
                bypass_cn: true,
                block_ads: false,
            },
        )
        .unwrap();
        let val: Value = serde_json::from_str(&built).unwrap();
        assert_eq!(val["routing"]["domainStrategy"], "IPIfNonMatch");
        let rules = val["routing"]["rules"].as_array().unwrap();
        assert!(rules.iter().any(|r| {
            r["outboundTag"] == "direct"
                && r["domain"]
                    .as_array()
                    .map(|arr| {
                        arr.iter().any(|d| d == "domain:ru")
                            && arr.iter().any(|d| d == "domain:su")
                            && arr.iter().any(|d| d == "domain:xn--p1ai")
                            && arr.iter().any(|d| d == "domain:vk.com")
                    })
                    .unwrap_or(false)
        }));
        assert!(rules.iter().any(|r| {
            r["outboundTag"] == "direct"
                && r["domain"]
                    .as_array()
                    .map(|arr| arr.iter().any(|d| d == "domain:cn") && arr.iter().any(|d| d == "domain:baidu.com"))
                    .unwrap_or(false)
        }));
    }

    #[test]
    fn subscription_balancer_repairs_observatory_fallback_and_geodata() {
        let raw_sub = r#"{
            "remarks": "Auto-Select EU",
            "outbounds": [
                {
                    "tag": "node-1",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "198.51.100.1", "port": 443, "users": [{ "id": "11111111-1111-1111-1111-111111111111", "encryption": "none" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                }
            ],
            "routing": {
                "balancers": [{
                    "tag": "auto-eu",
                    "selector": ["node-"],
                    "strategy": { "type": "leastLoad" }
                }],
                "rules": [
                    { "type": "field", "ip": ["geoip:private"], "outboundTag": "direct" },
                    { "type": "field", "domain": ["geosite:category-ads-all"], "outboundTag": "block" }
                ]
            }
        }"#;
        let parsed = crate::parser::parse_subscription_payload(raw_sub);
        assert_eq!(parsed.len(), 1);
        let built = build_xray_config_with_routing(
            &parsed[0],
            false,
            10808,
            10809,
            10085,
            RoutingOptions::default(),
        )
        .unwrap();
        let val: Value = serde_json::from_str(&built).unwrap();
        assert_eq!(val["routing"]["balancers"][0]["fallbackTag"], "node-1");
        assert!(val["burstObservatory"].is_object());
        assert_eq!(val["burstObservatory"]["subjectSelector"][0], "node-");
        let rules = val["routing"]["rules"].as_array().unwrap();
        assert!(!built.contains("geoip:"));
        assert!(!built.contains("geosite:"));
        assert!(rules.iter().any(|r| r["balancerTag"] == "auto-eu"));
    }
}
