use std::net::{Ipv4Addr, SocketAddr};
use std::time::Duration;
use tokio::sync::watch;

pub(crate) fn current_listener(receipt: &watch::Receiver<Option<SocketAddr>>) -> Option<SocketAddr> {
    let endpoint = (*receipt.borrow())?;
    if receipt.has_changed().is_err() || endpoint.ip() != Ipv4Addr::LOCALHOST || endpoint.port() == 0 {
        return None;
    }
    Some(endpoint)
}

pub(crate) async fn wait_for_listener(
    receipt: &mut watch::Receiver<Option<SocketAddr>>,
    timeout: Duration,
) -> Option<SocketAddr> {
    tokio::time::timeout(timeout, receipt.wait_for(Option::is_some))
        .await
        .ok()?
        .ok()?;
    current_listener(receipt)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn missing_or_ended_receipt_cannot_be_replaced_by_an_answering_port() {
        let socket = std::net::TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).unwrap();
        let (sender, receipt) = watch::channel(None);
        assert_eq!(current_listener(&receipt), None);
        let address = socket.local_addr().unwrap();
        sender.send_replace(Some(address));
        assert_eq!(current_listener(&receipt), Some(address));
        drop(sender);
        assert_eq!(current_listener(&receipt), None);
        assert!(std::net::TcpStream::connect(address).is_ok());
    }

    #[test]
    fn pending_receipt_expires_without_admitting_a_route() {
        let (_sender, mut receipt) = watch::channel(None);
        let runtime = tokio::runtime::Builder::new_current_thread()
            .enable_time()
            .build()
            .unwrap();
        assert_eq!(
            runtime.block_on(wait_for_listener(&mut receipt, Duration::ZERO)),
            None
        );
    }
}
