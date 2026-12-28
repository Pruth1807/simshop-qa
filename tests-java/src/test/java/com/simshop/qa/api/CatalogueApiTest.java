package com.simshop.qa.api;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

import com.simshop.qa.support.Catalogue;
import com.simshop.qa.support.Shop;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Catalogue")
class CatalogueApiTest {

    @Test
    @Tag("smoke")
    void guestsCanBrowse() {
        Shop.guest().request().get("/api/products").then()
                .statusCode(200).body("sku", hasItem(Catalogue.STARTER)).body("$", hasSize(8));
    }

    @Test
    void filtersByCategoryAndSearchTogether() {
        Shop.guest().request().queryParam("category", "ACCESSORY").queryParam("search", "USB")
                .get("/api/products").then()
                .statusCode(200).body("$", hasSize(2)).body("category", everyItem(is("ACCESSORY")));
    }

    @ParameterizedTest(name = "\"{0}\" is only text")
    @ValueSource(strings = {"%", "' OR 1=1 --", "_"})
    void searchTreatsSpecialCharactersAsText(String search) {
        Shop.guest().request().queryParam("search", search).get("/api/products").then()
                .statusCode(200).body("$", empty());
    }

    @Test
    void unknownCategoryAndProductAreRefused() {
        Shop.guest().request().queryParam("category", "PHONE").get("/api/products").then().statusCode(400);
        Shop.guest().request().get("/api/products/999999").then().statusCode(404).body("code", equalTo("NOT_FOUND"));
    }

    @ParameterizedTest(name = "stock {0} gives {1}")
    @CsvSource({"-1, 400", "0, 200", "10000, 200", "10001, 400"})
    void stockLimits(int stock, int status) {
        int id = Shop.guest().product("ESIM-EU").id();
        Shop.admin().setStock(id, stock).then().statusCode(status);
        Shop.admin().setStock(id, 100).then().statusCode(200);
    }
}
