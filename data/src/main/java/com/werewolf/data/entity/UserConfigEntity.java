package com.werewolf.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "user_config")
public class UserConfigEntity {
    @PrimaryKey
    @NonNull
    public String key = "";

    public String value;
}
