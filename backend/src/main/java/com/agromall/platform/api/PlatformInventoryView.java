package com.agromall.platform.api;

public record PlatformInventoryView(Long id,Long platformProductId,Integer availableStock,
                                    Integer activityReservedStock,Integer orderLockedStock,Long version,
                                    String productName,String imageUrl) {}
