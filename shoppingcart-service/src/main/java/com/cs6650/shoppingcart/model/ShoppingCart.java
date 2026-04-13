package com.cs6650.shoppingcart.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Shopping cart stored in the distributed KV database.
 * Key format: "cart:{customerId}", value: this object serialized as JSON.
 */
public class ShoppingCart {

    private Long customerId;
    private List<CartItem> items;

    public ShoppingCart() {
        this.items = new ArrayList<>();
    }

    public ShoppingCart(Long customerId) {
        this.customerId = customerId;
        this.items = new ArrayList<>();
    }

    public void addItem(CartItem item) {
        // If the same product already exists, increase its quantity and weight
        for (CartItem existing : items) {
            if (existing.getProductId().equals(item.getProductId())) {
                existing.setQuantity(existing.getQuantity() + item.getQuantity());
                existing.setTotalWeight(existing.getTotalWeight() + item.getTotalWeight());
                return;
            }
        }
        items.add(item);
    }

    public Long getCustomerId()      { return customerId; }
    public List<CartItem> getItems() { return items; }

    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public void setItems(List<CartItem> items)  { this.items = items; }
}
