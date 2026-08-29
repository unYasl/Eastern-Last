package com.eastern.command;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

@Getter
// 命令基类：aliases 是触发词，execute 收到的是去掉 "." 前缀后的参数数组
public abstract class Command {
    private final String[] aliases;
    private final String usage;

    public Command(String usage, String... aliases) {
        this.usage = usage;
        this.aliases = aliases;
    }

    public abstract void execute(final String[] arguments);

    public List<String> getCompletions(final String[] arguments) {
        return new ArrayList<>();
    }
}