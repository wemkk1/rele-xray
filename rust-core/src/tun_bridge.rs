use futures::{SinkExt, StreamExt};
use netstack_smoltcp::{StackBuilder, TcpListener, UdpSocket as StackUdpSocket};
use std::collections::HashMap;
use std::net::{IpAddr, Ipv4Addr, Ipv6Addr, SocketAddr};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;
use std::time::Duration;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::UdpSocket as TokioUdpSocket;
use tokio::sync::{mpsc, watch, Mutex, Semaphore};
use tokio_socks::tcp::Socks5Stream;

pub static RX_BYTES: AtomicU64 = AtomicU64::new(0);
pub static TX_BYTES: AtomicU64 = AtomicU64::new(0);

const MAX_CONCURRENT_TCP: usize = 512;
const MAX_UDP_SESSIONS: usize = 1024;
const UDP_IDLE_TIMEOUT: Duration = Duration::from_secs(30);

pub fn reset_traffic_counters() {
    RX_BYTES.store(0, Ordering::Relaxed);
    TX_BYTES.store(0, Ordering::Relaxed);
}

pub fn get_traffic_counters() -> (u64, u64) {
    (
        RX_BYTES.load(Ordering::Relaxed),
        TX_BYTES.load(Ordering::Relaxed),
    )
}

pub async fn run_tun_bridge(
    tun_fd: i32,
    socks_addr: SocketAddr,
    mut shutdown_rx: watch::Receiver<bool>,
) -> anyhow::Result<()> {
    reset_traffic_counters();

    let mut cfg = tun2::Configuration::default();
    #[cfg(unix)]
    cfg.raw_fd(tun_fd as std::os::unix::io::RawFd);
    #[cfg(not(unix))]
    cfg.raw_fd(tun_fd);

    let device = tun2::create_as_async(&cfg)?;
    let framed = device.into_framed();

    let (stack, runner, udp_socket, tcp_listener) = StackBuilder::default()
        .stack_buffer_size(512)
        .tcp_buffer_size(8192)
        .enable_udp(true)
        .enable_tcp(true)
        .enable_icmp(true)
        .mtu(1500)
        .build()?;

    let runner_handle = runner.map(|r| {
        tokio::spawn(async move {
            if let Err(e) = r.await {
                log::error!("netstack runner exited: {e}");
            }
        })
    });

    let (mut stack_sink, mut stack_stream) = stack.split();
    let (mut tun_sink, mut tun_stream) = framed.split();

    let mut s2t_shutdown = shutdown_rx.clone();
    let stack_to_tun = tokio::spawn(async move {
        loop {
            tokio::select! {
                _ = s2t_shutdown.changed() => {
                    if *s2t_shutdown.borrow() { break; }
                }
                pkt_res = stack_stream.next() => {
                    match pkt_res {
                        Some(Ok(pkt)) => {
                            if let Err(e) = tun_sink.send(pkt).await {
                                log::warn!("TUN write error: {e}");
                                break;
                            }
                        }
                        Some(Err(e)) => {
                            log::warn!("Stack read error: {e}");
                            break;
                        }
                        None => break,
                    }
                }
            }
        }
    });

    let mut t2s_shutdown = shutdown_rx.clone();
    let tun_to_stack = tokio::spawn(async move {
        loop {
            tokio::select! {
                _ = t2s_shutdown.changed() => {
                    if *t2s_shutdown.borrow() { break; }
                }
                pkt_res = tun_stream.next() => {
                    match pkt_res {
                        Some(Ok(pkt)) => {
                            if let Err(e) = stack_sink.send(pkt).await {
                                log::warn!("Stack write error: {e}");
                                break;
                            }
                        }
                        Some(Err(e)) => {
                            log::warn!("TUN read error: {e}");
                            break;
                        }
                        None => break,
                    }
                }
            }
        }
    });

    let tcp_handle = tcp_listener.map(|listener| {
        let shutdown = shutdown_rx.clone();
        tokio::spawn(async move {
            handle_tcp_connections(listener, socks_addr, shutdown).await;
        })
    });

    let udp_handle = udp_socket.map(|socket| {
        let shutdown = shutdown_rx.clone();
        tokio::spawn(async move {
            handle_udp_datagrams(socket, socks_addr, shutdown).await;
        })
    });

    let _ = shutdown_rx.wait_for(|&stop| stop).await;

    stack_to_tun.abort();
    tun_to_stack.abort();
    if let Some(h) = tcp_handle {
        h.abort();
    }
    if let Some(h) = udp_handle {
        h.abort();
    }
    if let Some(h) = runner_handle {
        h.abort();
    }

    let _ = stack_to_tun.await;
    let _ = tun_to_stack.await;

    Ok(())
}

async fn handle_tcp_connections(
    mut listener: TcpListener,
    socks_addr: SocketAddr,
    mut shutdown_rx: watch::Receiver<bool>,
) {
    let tcp_sem = Arc::new(Semaphore::new(MAX_CONCURRENT_TCP));

    loop {
        tokio::select! {
            _ = shutdown_rx.changed() => {
                if *shutdown_rx.borrow() {
                    break;
                }
            }
            next = listener.next() => {
                let Some((tun_stream, _local_addr, remote_addr)) = next else {
                    break;
                };
                let Ok(permit) = tcp_sem.clone().try_acquire_owned() else {
                    continue;
                };
                let mut conn_shutdown = shutdown_rx.clone();
                tokio::spawn(async move {
                    let _permit = permit;
                    let connect_res = tokio::time::timeout(
                        Duration::from_secs(5),
                        Socks5Stream::connect(socks_addr, remote_addr),
                    ).await;

                    match connect_res {
                        Ok(Ok(socks_stream)) => {
                            let (mut tun_r, mut tun_w) = tokio::io::split(tun_stream);
                            let (mut socks_r, mut socks_w) = tokio::io::split(socks_stream);

                            let tx_fut = async {
                                let mut buf = vec![0u8; 16384];
                                loop {
                                    let n = tun_r.read(&mut buf).await?;
                                    if n == 0 {
                                        let _ = socks_w.shutdown().await;
                                        break;
                                    }
                                    socks_w.write_all(&buf[..n]).await?;
                                    TX_BYTES.fetch_add(n as u64, Ordering::Relaxed);
                                }
                                Ok::<(), std::io::Error>(())
                            };

                            let rx_fut = async {
                                let mut buf = vec![0u8; 16384];
                                loop {
                                    let n = socks_r.read(&mut buf).await?;
                                    if n == 0 {
                                        let _ = tun_w.shutdown().await;
                                        break;
                                    }
                                    tun_w.write_all(&buf[..n]).await?;
                                    RX_BYTES.fetch_add(n as u64, Ordering::Relaxed);
                                }
                                Ok::<(), std::io::Error>(())
                            };

                            tokio::select! {
                                _ = conn_shutdown.changed() => {}
                                _ = async { let _ = tokio::join!(tx_fut, rx_fut); } => {}
                            }
                        }
                        Ok(Err(e)) => {
                            log::debug!("SOCKS5 TCP connect to {remote_addr} failed: {e}");
                        }
                        Err(_) => {
                            log::debug!("SOCKS5 TCP connect to {remote_addr} timed out");
                        }
                    }
                });
            }
        }
    }
}

async fn handle_udp_datagrams(
    udp_socket: StackUdpSocket,
    socks_addr: SocketAddr,
    mut shutdown_rx: watch::Receiver<bool>,
) {
    let (mut udp_read, mut udp_write) = udp_socket.split();
    let (reply_tx, mut reply_rx) = mpsc::channel::<(Vec<u8>, SocketAddr, SocketAddr)>(512);

    let writer_task = tokio::spawn(async move {
        while let Some(msg) = reply_rx.recv().await {
            if let Err(e) = udp_write.send(msg).await {
                log::debug!("Stack UDP write error: {e}");
                break;
            }
        }
    });

    type UdpSessionSender = mpsc::Sender<(Vec<u8>, SocketAddr)>;
    #[derive(Clone)]
    struct UdpSessionEntry {
        tx: UdpSessionSender,
        last_active: std::time::Instant,
    }
    let sessions: Arc<Mutex<HashMap<SocketAddr, UdpSessionEntry>>> =
        Arc::new(Mutex::new(HashMap::new()));

    loop {
        tokio::select! {
            _ = shutdown_rx.changed() => {
                if *shutdown_rx.borrow() {
                    break;
                }
            }
            next = udp_read.next() => {
                let Some((payload, src_addr, dst_addr)) = next else {
                    break;
                };

                let existing_tx = {
                    let mut guard = sessions.lock().await;
                    if let Some(entry) = guard.get_mut(&src_addr) {
                        entry.last_active = std::time::Instant::now();
                        Some(entry.tx.clone())
                    } else {
                        None
                    }
                };

                if let Some(tx) = existing_tx {
                    let _ = tx.try_send((payload, dst_addr));
                    continue;
                }

                let (pkt_tx, mut pkt_rx) = mpsc::channel::<(Vec<u8>, SocketAddr)>(128);
                {
                    let mut guard = sessions.lock().await;
                    if guard.len() >= MAX_UDP_SESSIONS {
                        if let Some(oldest_key) = guard
                            .iter()
                            .min_by_key(|(_, e)| e.last_active)
                            .map(|(&k, _)| k)
                        {
                            guard.remove(&oldest_key);
                        }
                    }
                    guard.insert(
                        src_addr,
                        UdpSessionEntry {
                            tx: pkt_tx.clone(),
                            last_active: std::time::Instant::now(),
                        },
                    );
                }
                let _ = pkt_tx.try_send((payload, dst_addr));

                let reply_tx_clone = reply_tx.clone();
                let sessions_clone = sessions.clone();
                let sess_shutdown = shutdown_rx.clone();
                tokio::spawn(async move {
                    if let Err(e) = run_socks5_udp_session(
                        src_addr,
                        socks_addr,
                        &mut pkt_rx,
                        reply_tx_clone,
                        sess_shutdown,
                    ).await {
                        log::debug!("UDP session {src_addr} ended: {e}");
                    }
                    let mut guard = sessions_clone.lock().await;
                    guard.remove(&src_addr);
                });
            }
        }
    }

    writer_task.abort();
}

async fn run_socks5_udp_session(
    client_addr: SocketAddr,
    socks_addr: SocketAddr,
    pkt_rx: &mut mpsc::Receiver<(Vec<u8>, SocketAddr)>,
    reply_tx: mpsc::Sender<(Vec<u8>, SocketAddr, SocketAddr)>,
    mut shutdown_rx: watch::Receiver<bool>,
) -> anyhow::Result<()> {
    let mut ctrl_stream = tokio::time::timeout(
        Duration::from_secs(5),
        tokio::net::TcpStream::connect(socks_addr),
    )
    .await??;

    let relay_addr = tokio::time::timeout(Duration::from_secs(5), async {
        ctrl_stream.write_all(&[0x05, 0x01, 0x00]).await?;
        let mut method_resp = [0u8; 2];
        ctrl_stream.read_exact(&mut method_resp).await?;
        if method_resp != [0x05, 0x00] {
            anyhow::bail!("SOCKS5 auth failed for UDP associate");
        }

        ctrl_stream
            .write_all(&[0x05, 0x03, 0x00, 0x01, 0, 0, 0, 0, 0, 0])
            .await?;

        let mut hdr = [0u8; 4];
        ctrl_stream.read_exact(&mut hdr).await?;
        if hdr[1] != 0x00 {
            anyhow::bail!("SOCKS5 UDP associate rejected: {}", hdr[1]);
        }

        let relay_ip = match hdr[3] {
            0x01 => {
                let mut b = [0u8; 4];
                ctrl_stream.read_exact(&mut b).await?;
                IpAddr::V4(Ipv4Addr::from(b))
            }
            0x04 => {
                let mut b = [0u8; 16];
                ctrl_stream.read_exact(&mut b).await?;
                IpAddr::V6(Ipv6Addr::from(b))
            }
            0x03 => {
                let mut len = [0u8; 1];
                ctrl_stream.read_exact(&mut len).await?;
                let mut domain = vec![0u8; len[0] as usize];
                ctrl_stream.read_exact(&mut domain).await?;
                socks_addr.ip()
            }
            _ => anyhow::bail!("Unsupported SOCKS5 ATYP"),
        };

        let mut port_buf = [0u8; 2];
        ctrl_stream.read_exact(&mut port_buf).await?;
        let relay_port = u16::from_be_bytes(port_buf);
        let addr = if relay_ip.is_unspecified() {
            SocketAddr::new(socks_addr.ip(), relay_port)
        } else {
            SocketAddr::new(relay_ip, relay_port)
        };
        if !addr.ip().is_loopback() || relay_port == 0 {
            anyhow::bail!("Unsafe SOCKS5 UDP relay address");
        }
        Ok::<SocketAddr, anyhow::Error>(addr)
    })
    .await??;

    let local_udp = TokioUdpSocket::bind("127.0.0.1:0").await?;
    local_udp.connect(relay_addr).await?;

    let mut recv_buf = vec![0u8; 65535];

    loop {
        tokio::select! {
            _ = shutdown_rx.changed() => {
                if *shutdown_rx.borrow() {
                    break;
                }
            }
            _ = tokio::time::sleep(UDP_IDLE_TIMEOUT) => {
                break;
            }
            outbound = pkt_rx.recv() => {
                let Some((payload, dst_addr)) = outbound else {
                    break;
                };
                TX_BYTES.fetch_add(payload.len() as u64, Ordering::Relaxed);
                let framed = encode_socks5_udp_packet(dst_addr, &payload);
                local_udp.send(&framed).await?;
            }
            inbound = local_udp.recv(&mut recv_buf) => {
                let n = inbound?;
                if let Some((src_remote, data)) = decode_socks5_udp_packet(&recv_buf[..n]) {
                    RX_BYTES.fetch_add(data.len() as u64, Ordering::Relaxed);
                    let _ = reply_tx.try_send((data.to_vec(), src_remote, client_addr));
                }
            }
        }
    }

    Ok(())
}

fn encode_socks5_udp_packet(dst: SocketAddr, payload: &[u8]) -> Vec<u8> {
    let mut buf = Vec::with_capacity(24 + payload.len());
    buf.extend_from_slice(&[0x00, 0x00, 0x00]);
    match dst {
        SocketAddr::V4(v4) => {
            buf.push(0x01);
            buf.extend_from_slice(&v4.ip().octets());
            buf.extend_from_slice(&v4.port().to_be_bytes());
        }
        SocketAddr::V6(v6) => {
            buf.push(0x04);
            buf.extend_from_slice(&v6.ip().octets());
            buf.extend_from_slice(&v6.port().to_be_bytes());
        }
    }
    buf.extend_from_slice(payload);
    buf
}

fn decode_socks5_udp_packet(packet: &[u8]) -> Option<(SocketAddr, &[u8])> {
    if packet.len() < 4 || packet[2] != 0x00 {
        return None;
    }
    match packet[3] {
        0x01 if packet.len() >= 10 => {
            let ip = IpAddr::V4(Ipv4Addr::new(packet[4], packet[5], packet[6], packet[7]));
            let port = u16::from_be_bytes([packet[8], packet[9]]);
            Some((SocketAddr::new(ip, port), &packet[10..]))
        }
        0x04 if packet.len() >= 22 => {
            let mut octets = [0u8; 16];
            octets.copy_from_slice(&packet[4..20]);
            let ip = IpAddr::V6(Ipv6Addr::from(octets));
            let port = u16::from_be_bytes([packet[20], packet[21]]);
            Some((SocketAddr::new(ip, port), &packet[22..]))
        }
        _ => None,
    }
}
