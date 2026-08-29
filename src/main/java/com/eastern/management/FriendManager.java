package com.eastern.management;

import com.eastern.util.IMinecraft;
import lombok.Getter;

import java.util.concurrent.CopyOnWriteArrayList;

// 好友名单，Aura 之类的模块判断"这人能不能打"就查它
public class FriendManager implements IMinecraft {
    @Getter
    private static final CopyOnWriteArrayList<String> friends = new CopyOnWriteArrayList<>();

    public FriendManager() {
        instance.getEventManager().register(this);
    }

    public void addFriend(String name) {
        if (!friends.contains(name)) {
            friends.add(name);
        }
    }

    public void removeFriend(String name) {
        friends.remove(name);
    }

    public boolean isFriend(String name) {
        return friends.contains(name);
    }
}