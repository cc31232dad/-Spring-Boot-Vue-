package com.agromall.platform.api;

import com.agromall.platform.domain.PlatformStockLedger;
import java.util.List;

public record ProcurementTraceView(List<ProcurementEventView> events, List<FundLedgerView> funds,
                                   List<PlatformStockLedger> inventory) {}
