// One generation for the lifetime of the original worker process.
pub(crate) enum WorkerSlot<T> {
    Fresh,
    Starting,
    Ready(T),
    Retired,
}

impl<T> WorkerSlot<T> {
    pub(crate) fn claim_start(&mut self) -> bool {
        if !matches!(self, Self::Fresh) {
            return false;
        }
        *self = Self::Starting;
        true
    }

    pub(crate) fn publish(&mut self, transport: T) -> Result<(), T> {
        if !matches!(self, Self::Starting) {
            return Err(transport);
        }
        *self = Self::Ready(transport);
        Ok(())
    }

    pub(crate) fn transport(&self) -> Option<&T> {
        match self {
            Self::Ready(transport) => Some(transport),
            _ => None,
        }
    }

    pub(crate) fn retire(&mut self) -> Option<T> {
        match std::mem::replace(self, Self::Retired) {
            Self::Ready(transport) => Some(transport),
            _ => None,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::WorkerSlot;

    #[test]
    fn revocation_during_start_refuses_late_transport_and_replacement() {
        let mut slot = WorkerSlot::Fresh;
        assert!(slot.claim_start());
        assert!(!slot.claim_start());
        assert_eq!(slot.retire(), None);
        assert_eq!(slot.publish("original"), Err("original"));
        assert_eq!(slot.transport(), None);
        assert!(!slot.claim_start());
    }

    #[test]
    fn retirement_transfers_the_original_transport_once() {
        let mut slot = WorkerSlot::Fresh;
        assert!(slot.claim_start());
        assert_eq!(slot.publish("original"), Ok(()));
        assert_eq!(slot.transport(), Some(&"original"));
        assert_eq!(slot.publish("successor"), Err("successor"));
        assert_eq!(slot.retire(), Some("original"));
        assert_eq!(slot.transport(), None);
        assert_eq!(slot.retire(), None);
    }
}
