package com.cs6650.shoppingcart.model;

/**
 * A single item in a shopping cart, including the pre-calculated total weight.
 * Weight = product unit weight × quantity (computed during add-to-cart).
 */
public class CartItem {

    private Long productId;
    private Integer quantity;
    private Integer unitWeight;
    private Integer totalWeight;

    public CartItem() {}

    public CartItem(Long productId, Integer quantity, Integer unitWeight) {
        this.productId = productId;
        this.quantity = quantity;
        this.unitWeight = unitWeight;
        this.totalWeight = unitWeight * quantity;
    }

    public Long getProductId()       { return productId; }
    public Integer getQuantity()     { return quantity; }
    public Integer getUnitWeight()   { return unitWeight; }
    public Integer getTotalWeight()  { return totalWeight; }

    public void setProductId(Long productId)         { this.productId = productId; }
    public void setQuantity(Integer quantity)         { this.quantity = quantity; }
    public void setUnitWeight(Integer unitWeight)     { this.unitWeight = unitWeight; }
    public void setTotalWeight(Integer totalWeight)   { this.totalWeight = totalWeight; }
}
