package deliverycore

func configureOperationClock(o *SendOperation) { o.useElapsedClock(elapsedMilliseconds) }
