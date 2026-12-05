package utils;

import org.apache.commons.cli.MissingOptionException;
import org.apache.commons.cli.Option;
import org.junit.Test;

import java.util.Properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CommandUtilsTest {
    private static final String SERVER = "-DserverAddress=127.0.0.1:1099";

    @Test
    public void readsEveryProperty() throws Exception {
        Properties properties = CommandUtils.parseCommandLine(new String[]{SERVER, "-Daction=open"},
                option("serverAddress", true), option("action", true));
        assertEquals("127.0.0.1:1099", properties.getProperty("serverAddress"));
        assertEquals("open", properties.getProperty("action"));
    }

    @Test(expected = MissingOptionException.class)
    public void missingRequiredOptionIsAnError() throws Exception {
        // Antes alcanzaba con que hubiera algun -D
        CommandUtils.parseCommandLine(new String[]{SERVER}, option("serverAddress", true), option("action", true));
    }

    @Test
    public void missingOptionalOptionIsFine() throws Exception {
        Properties properties = CommandUtils.parseCommandLine(new String[]{SERVER},
                option("serverAddress", true), option("state", false));
        assertNull(properties.getProperty("state"));
    }

    private static Option option(String name, boolean required) {
        Option option = new Option(CommandUtils.JAVA_OPT, "test option " + name);
        option.setArgName(name);
        option.setRequired(required);
        return option;
    }
}
