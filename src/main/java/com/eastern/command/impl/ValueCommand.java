package com.eastern.command.impl;

import com.eastern.Eastern;
import com.eastern.command.Command;
import com.eastern.module.Module;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.module.value.impl.StringValue;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * 设置值命令（参考 LiquidBounce CommandValue）：
 * .set <module> <value> <newValue> —— 修改设置值
 * .set <module> <value> —— 查看当前值
 * 支持 Bool / Number / Mode / String / Color("r,g,b")。
 */
public final class ValueCommand extends Command {

    public ValueCommand() {
        super(".set <module> <value> [newValue]", "set");
    }

    @Override
    public void execute(final String[] arguments) {
        if (arguments.length < 3) {
            Util.log(this.getUsage());
            return;
        }

        final Module module = findModule(arguments[1]);
        if (module == null) {
            Util.log(Formatting.RED + "Module not found: " + arguments[1]);
            return;
        }

        final Value value = findValue(module, arguments[2]);
        if (value == null) {
            Util.log(Formatting.RED + "Value not found: " + arguments[2]);
            return;
        }

        // 查看当前值
        if (arguments.length == 3) {
            Util.log(String.format("%s.%s = %s", module.getName(), value.getName(), formatValue(value)));
            return;
        }

        // 修改值
        final String input = joinFrom(arguments, 3);
        try {
            if (value instanceof BoolValue boolValue) {
                final boolean parsed = parseBoolean(input);
                boolValue.setValue(parsed);
            } else if (value instanceof NumberValue numberValue) {
                numberValue.setValue(Float.parseFloat(input));
            } else if (value instanceof ModeValue modeValue) {
                if (!containsIgnoreCase(modeValue.getModes(), input)) {
                    Util.log(Formatting.RED + "Invalid mode. Options: " + String.join(", ", modeValue.getModes()));
                    return;
                }
                modeValue.setValue(input);
            } else if (value instanceof ColorValue colorValue) {
                final Color color = parseColor(input);
                if (color == null) {
                    Util.log(Formatting.RED + "Invalid color. Use: r,g,b (e.g. 255,128,64)");
                    return;
                }
                colorValue.setValue(color);
            } else if (value instanceof StringValue stringValue) {
                stringValue.setValue(input);
            } else {
                Util.log(Formatting.RED + "This value type cannot be set via command.");
                return;
            }
            Util.log(String.format("Set %s.%s to %s", module.getName(), value.getName(), formatValue(value)));
        } catch (NumberFormatException exception) {
            Util.log(Formatting.RED + "Invalid number: " + input);
        }
    }

    private Module findModule(final String name) {
        for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
            if (module.getName().replace(" ", "").equalsIgnoreCase(name.replace(" ", ""))) {
                return module;
            }
        }
        return null;
    }

    private Value findValue(final Module module, final String name) {
        for (Value value : module.getValues()) {
            if (value.getName().replace(" ", "").equalsIgnoreCase(name.replace(" ", ""))) {
                return value;
            }
        }
        return null;
    }

    private static String formatValue(final Value value) {
        if (value instanceof BoolValue boolValue) {
            return String.valueOf(boolValue.getValue());
        }
        if (value instanceof NumberValue numberValue) {
            return String.valueOf(numberValue.getValue());
        }
        if (value instanceof ModeValue modeValue) {
            return modeValue.getValue();
        }
        if (value instanceof ColorValue colorValue) {
            final Color c = colorValue.getValue();
            return c.getRed() + "," + c.getGreen() + "," + c.getBlue();
        }
        if (value instanceof StringValue stringValue) {
            return "\"" + stringValue.getValue() + "\"";
        }
        return value.toString();
    }

    private static boolean parseBoolean(final String input) {
        if (input.equalsIgnoreCase("true") || input.equalsIgnoreCase("on") || input.equalsIgnoreCase("1")) {
            return true;
        }
        if (input.equalsIgnoreCase("false") || input.equalsIgnoreCase("off") || input.equalsIgnoreCase("0")) {
            return false;
        }
        throw new NumberFormatException("not a boolean");
    }

    private static Color parseColor(final String input) {
        final String[] parts = input.split(",");
        if (parts.length != 3) return null;
        try {
            final int r = Integer.parseInt(parts[0].trim());
            final int g = Integer.parseInt(parts[1].trim());
            final int b = Integer.parseInt(parts[2].trim());
            if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) return null;
            return new Color(r, g, b);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static boolean containsIgnoreCase(final String[] array, final String target) {
        for (String s : array) {
            if (s.equalsIgnoreCase(target)) return true;
        }
        return false;
    }

    private static String joinFrom(final String[] arguments, final int start) {
        final StringBuilder builder = new StringBuilder();
        for (int i = start; i < arguments.length; i++) {
            builder.append(arguments[i]);
            if (i < arguments.length - 1) builder.append(" ");
        }
        return builder.toString();
    }

    @Override
    public List<String> getCompletions(final String[] arguments) {
        final List<String> completions = new ArrayList<>();
        if (arguments.length == 2) {
            for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
                completions.add(module.getName().replace(" ", ""));
            }
        } else if (arguments.length == 3) {
            final Module module = findModule(arguments[1]);
            if (module != null) {
                for (Value value : module.getValues()) {
                    completions.add(value.getName().replace(" ", ""));
                }
            }
        } else if (arguments.length == 4) {
            final Module module = findModule(arguments[1]);
            if (module != null) {
                final Value value = findValue(module, arguments[2]);
                if (value instanceof BoolValue) {
                    completions.add("true");
                    completions.add("false");
                } else if (value instanceof ModeValue modeValue) {
                    completions.addAll(List.of(modeValue.getModes()));
                }
            }
        }
        return completions;
    }
}
