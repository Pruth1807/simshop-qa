package com.simshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DatabaseUrlTest {

    @Test
    void readsANeonAddressAndUsesTheDirectHost() {
        assertThat(DatabaseUrl.toSpringProperties("postgresql://shop:p%40s+s@ep-calm-1-pooler.eu-central-1.aws.neon.tech"
                + "/neondb?sslmode=require&channel_binding=require\n"))
                .containsEntry("spring.datasource.url", "jdbc:postgresql://ep-calm-1.eu-central-1.aws.neon.tech"
                        + "/neondb?sslmode=require&channelBinding=require")
                .containsEntry("spring.datasource.username", "shop")
                .containsEntry("spring.datasource.password", "p@s+s");
    }

    @Test
    void refusesAnAddressWithoutALoginAndKeepsItOutOfTheMessage() {
        assertThatThrownBy(() -> DatabaseUrl.toSpringProperties("postgresql://secret@host/db"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageNotContaining("secret");
    }
}
