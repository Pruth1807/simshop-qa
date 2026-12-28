package com.simshop.qa.support;

/** The seeded products, by SKU. */
public final class Catalogue {
    public static final String STARTER = "PLAN-10GB";     // €10.00
    public static final String EVERYDAY = "PLAN-50GB";    // €20.00
    public static final String UNLIMITED = "PLAN-UNL";    // €35.00
    public static final String CASE = "ACC-CASE";         // €14.99
    public static final String CHARGER = "ACC-CHRG";      // €24.99

    private Catalogue() {
    }

    public static Shop.Line line(String sku, int quantity) {
        return new Shop.Line(Shop.guest().product(sku).id(), quantity);
    }

    public static void setStock(String sku, int stock) {
        Shop.admin().setStock(Shop.guest().product(sku).id(), stock).then().statusCode(200);
    }

    public static void restock() {
        for (String sku : new String[] {STARTER, EVERYDAY, UNLIMITED, CASE, CHARGER}) {
            setStock(sku, 100);
        }
    }
}
