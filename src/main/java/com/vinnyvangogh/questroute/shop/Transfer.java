package com.vinnyvangogh.questroute.shop;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** A spare handed from one member to another. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public final class Transfer
{
	private final String from;
	private final String to;
	private final long count;
}
