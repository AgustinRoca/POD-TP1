package utils;

import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.MissingOptionException;
import org.apache.commons.cli.Option;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;

import java.util.Properties;

public abstract class CommandUtils {
    public static final String SERVER_ADDRESS_PARAMETER = "serverAddress";
    public static final String JAVA_OPT = "D";
    public static final Option serverAddressOption = new Option(JAVA_OPT, "sets the server address in format: address:port");
    static {
        serverAddressOption.setArgName(SERVER_ADDRESS_PARAMETER);
        serverAddressOption.setRequired(true);
        serverAddressOption.setArgs(2);
    }

    public static Properties parseCommandLine(String[] args, Option... optionArray) throws ParseException {
        Options options = new Options();

        for (Option option : optionArray) {
            option.setArgs(2);
            options.addOption(option);
        }

        Properties properties = new DefaultParser().parse(options, args, true).getOptionProperties(JAVA_OPT);

        // Todas las opciones son -D, asi que commons-cli solo verifica que haya algun -D:
        // las requeridas se verifican aca por nombre
        for (Option option : optionArray) {
            if (option.isRequired() && properties.getProperty(option.getArgName()) == null)
                throw new MissingOptionException("Missing required option: -D" + option.getArgName() + "=...");
        }
        return properties;
    }
}
