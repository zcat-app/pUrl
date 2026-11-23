use nym_client_core::error::ClientCoreError;
use nym_sdk::mixnet::{MixnetClientBuilder, NetworkRequesterSelector, Socks5, Socks5MixnetClient};
use std::net::{Ipv4Addr, SocketAddr};
use std::time::Duration;
use tokio::sync::watch;

#[cfg(target_os = "android")]
mod android;
mod listener;
#[cfg(any(target_os = "android", test))]
mod worker_slot;
use listener::{current_listener, wait_for_listener};

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
#[repr(i32)]
pub enum StartFailure {
    RequesterIdentity = -2,
    Sdk = -3,
    Listener = -4,
    NetworkTopology = -5,
    NetworkDirectory = -6,
    Gateway = -7,
    Entry = -8,
}

impl From<nym_sdk::Error> for StartFailure {
    fn from(error: nym_sdk::Error) -> Self {
        use nym_sdk::Error::{ClientCoreError as Client, GatewayDirectoryError};

        match error {
            Client(ClientCoreError::InsufficientNetworkTopology(_)) => Self::NetworkTopology,
            GatewayDirectoryError(_)
            | Client(ClientCoreError::ListOfNymApisIsEmpty | ClientCoreError::NymApiQueryFailure { .. }) =>
                Self::NetworkDirectory,
            Client(ClientCoreError::NoGatewayWithId(_) | ClientCoreError::UnsupportedEntry { .. }) => Self::Entry,
            Client(ClientCoreError::GatewayClientError { .. }
                | ClientCoreError::GatewayConnectionFailure { .. }
                | ClientCoreError::GatewayConnectionTimeout
                | ClientCoreError::NoGatewaysOnNetwork) => Self::Gateway,
            _ => Self::Sdk,
        }
    }
}

/// The app worker retains this original instance for one generation.
pub struct Transport {
    client: Socks5MixnetClient,
    listener: watch::Receiver<Option<SocketAddr>>,
}

impl Transport {
    /// The worker supplies the exact requester covered by its admission evidence.
    /// The worker owns the outer startup deadline and process retirement.
    pub async fn start(
        exact_requester: &str,
        exact_entry: Option<&str>,
        bind_timeout: Duration,
    ) -> Result<Self, StartFailure> {
        let requester = NetworkRequesterSelector::exact(exact_requester.to_owned())
            .map_err(|_| StartFailure::RequesterIdentity)?;
        requester.require_directory_listing().await.map_err(|_| StartFailure::NetworkDirectory)?;
        let loopback = SocketAddr::from((Ipv4Addr::LOCALHOST, 0));
        let client = if let Some(entry) = exact_entry {
            let mut socks = Socks5::new(exact_requester.to_owned());
            socks.bind_address = loopback;
            let client = MixnetClientBuilder::new_ephemeral()
                .socks5_config(socks)
                .request_gateway(entry.to_owned())
                .build()?
                .connect_to_mixnet_via_socks5()
                .await?;
            if client.nym_address().gateway().to_base58_string() != entry {
                client.disconnect().await;
                return Err(StartFailure::Entry);
            }
            client
        } else {
            Socks5MixnetClient::connect_with(requester, Some(loopback)).await?
        };
        let listener = client.listener_receipt();
        let mut transport = Self { client, listener };
        if wait_for_listener(&mut transport.listener, bind_timeout).await.is_none() {
            transport.stop().await;
            return Err(StartFailure::Listener);
        }
        Ok(transport)
    }

    /// Check current original-listener authority without connecting to the local port.
    pub fn endpoint(&self) -> Option<SocketAddr> {
        current_listener(&self.listener)
    }

    pub async fn stop(self) {
        self.client.disconnect().await;
    }
}
