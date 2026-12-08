package com.editora.run;

import java.util.List;

import com.editora.config.RunConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SpringBootLaunchTest {

    private static RunConfiguration boot(String profiles, String args, String vmArgs, String env) {
        return new RunConfiguration(
                "App", ScriptRunCommand.SPRING_BOOT, profiles, "com.x.App", "", args, vmArgs, "", env, "");
    }

    @Test
    void theProfilesFieldIsWhatAConfigurationActivates() {
        assertEquals(
                List.of("dev", "local"),
                SpringBootLaunch.of(boot("dev, local", "", "", "")).profiles());
        assertEquals(SpringBootLaunch.NONE, SpringBootLaunch.of(boot("", "", "", "")));
        assertEquals(SpringBootLaunch.NONE, SpringBootLaunch.of(null));
    }

    @Test
    void anArgumentBeatsASystemPropertyWhichBeatsTheEnvironment() {
        assertEquals(
                List.of("prod"),
                SpringBootLaunch.of(boot("dev", "--spring.profiles.active=prod", "", ""))
                        .profiles(),
                "the user's own argument comes after the field's");
        assertEquals(
                List.of("qa"),
                SpringBootLaunch.of(boot("", "", "-Dspring.profiles.active=qa", "SPRING_PROFILES_ACTIVE=ci"))
                        .profiles());
        assertEquals(
                List.of("ci"),
                SpringBootLaunch.of(boot("", "", "", "SPRING_PROFILES_ACTIVE=ci"))
                        .profiles());
        assertEquals(
                List.of("a", "b"),
                SpringBootLaunch.of(boot("", "--spring.profiles.include=a,b", "-Dspring.profiles.include=c", ""))
                        .include(),
                "an argument's include beats a -D one");
        assertEquals(
                List.of("c"),
                SpringBootLaunch.of(boot("", "", "", "SPRING_PROFILES_INCLUDE=c"))
                        .include());

        assertEquals(
                9191,
                SpringBootLaunch.of(boot("", "--server.port=9191", "-Dserver.port=9292", "SERVER_PORT=9393"))
                        .port());
        assertEquals(
                9292,
                SpringBootLaunch.of(boot("", "", "-Dserver.port=9292", "SERVER_PORT=9393"))
                        .port());
        assertEquals(
                9393, SpringBootLaunch.of(boot("", "", "", "SERVER_PORT=9393")).port());
        assertNull(SpringBootLaunch.of(boot("", "--server.port=0", "", "")).port(), "0 is a random port");
        assertNull(
                SpringBootLaunch.of(boot("", "--server.port=${PORT}", "", "")).port());
    }

    @Test
    void aJavaConfigurationNamesNothing() {
        RunConfiguration java =
                new RunConfiguration("A", "java", "", "com.x.A", "", "--server.port=1234", "", "", "", "");
        assertEquals(SpringBootLaunch.NONE, SpringBootLaunch.of(java));
    }
}
