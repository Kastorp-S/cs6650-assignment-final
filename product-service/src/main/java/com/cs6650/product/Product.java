package com.cs6650.product;

/**
 * Product entity stored in the distributed KV database as a JSON string.
 *
 * Field constraints (from Assignment 2 spec):
 *   productId    — positive integer, zero disallowed
 *   sku          — 10 random uppercase alphanumeric characters
 *   manufacturer — free-text string
 *   categoryId   — integer in [1, 100_000]
 *   weight       — integer in [1_000, 10_000] (grams)
 *   someOtherId  — positive integer, zero disallowed
 */
public class Product {

    private Long productId;
    private String sku;
    private String manufacturer;
    private Integer categoryId;
    private Integer weight;
    private Long someOtherId;

    public Product() {}

    public Product(Long productId, String sku, String manufacturer,
                   Integer categoryId, Integer weight, Long someOtherId) {
        this.productId = productId;
        this.sku = sku;
        this.manufacturer = manufacturer;
        this.categoryId = categoryId;
        this.weight = weight;
        this.someOtherId = someOtherId;
    }

    public Long getProductId()       { return productId; }
    public String getSku()           { return sku; }
    public String getManufacturer()  { return manufacturer; }
    public Integer getCategoryId()   { return categoryId; }
    public Integer getWeight()       { return weight; }
    public Long getSomeOtherId()     { return someOtherId; }

    public void setProductId(Long productId)          { this.productId = productId; }
    public void setSku(String sku)                    { this.sku = sku; }
    public void setManufacturer(String manufacturer)  { this.manufacturer = manufacturer; }
    public void setCategoryId(Integer categoryId)     { this.categoryId = categoryId; }
    public void setWeight(Integer weight)             { this.weight = weight; }
    public void setSomeOtherId(Long someOtherId)      { this.someOtherId = someOtherId; }
}
