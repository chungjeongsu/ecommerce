package com.ecommerce.project.product.internal.application.command;

import java.util.List;

public record AddOptionCommand(Long sellerId, Long productId, String name, List<String> values) {
}
