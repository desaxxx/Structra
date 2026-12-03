package com.desoi.structra;

import com.desoi.structra.command.MainCommand;
import com.desoi.structra.history.HistoryLocks;
import com.desoi.structra.task.RunningTasks;
import com.desoi.structra.history.UndoneHistories;
import com.desoi.structra.listener.BukkitListener;
import com.desoi.structra.listener.LegacyUndoneEntityListener;
import com.desoi.structra.listener.UndoneEntityListener;
import com.desoi.structra.util.ItemCreator;
import com.desoi.structra.util.Util;
import com.desoi.structra.util.Wrapper;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SingleLineChart;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Objects;

public class Structra extends JavaPlugin {
    public static final String FILE_EXTENSION = ".structra";
    public static final ItemStack SELECTOR_TOOL = ItemCreator.of(Material.STICK).name("<#e4e471>Structra Tool").get();

    private static Structra instance;

    public static Structra getInstance() {
        return instance;
    }

    private File savesFolder;
    private File historyFolder;
    private Wrapper wrapper;
    private UndoneHistories undoneHistories;

    @Override
    public void onEnable() {
        instance = this;

        PluginCommand command = Objects.requireNonNull(getCommand("structra"), "structra command missing from plugin.yml");
        MainCommand mainCommand = new MainCommand();
        command.setExecutor(mainCommand);
        command.setTabCompleter(mainCommand);

        Bukkit.getPluginManager().registerEvents(new BukkitListener(), this);

        initFolders();
        HistoryLocks.clear();
        RunningTasks.clear();

        undoneHistories = new UndoneHistories(this, new File(getDataFolder(), "undone-histories.json"));
        if (Util.classExists("org.bukkit.event.world.EntitiesLoadEvent")) {
            Bukkit.getPluginManager().registerEvents(new UndoneEntityListener(undoneHistories), this);
        } else {
            Bukkit.getPluginManager().registerEvents(new LegacyUndoneEntityListener(this, undoneHistories), this);
        }

        wrapper = new Wrapper(this);
        initMetrics();
    }

    @Override
    public void onDisable() {
        if (undoneHistories != null) undoneHistories.save();
        instance = null;
    }

    private void initFolders() {
        if(!getDataFolder().exists()) //noinspection ResultOfMethodCallIgnored
            getDataFolder().mkdirs();
        savesFolder = new File(getDataFolder(), "saves");
        if(!savesFolder.exists()) //noinspection ResultOfMethodCallIgnored
            savesFolder.mkdirs();
        historyFolder = new File(getDataFolder(), "history");
        if(!historyFolder.exists()) //noinspection ResultOfMethodCallIgnored
            historyFolder.mkdirs();
    }

    private void initMetrics() {
        Metrics metrics = new Metrics(this,26802);
        metrics.addCustomChart(new SingleLineChart("saves", () -> Util.savesFileNames().size()));
    }

    public File getSavesFolder() {
        return savesFolder;
    }

    public File getHistoryFolder() {
        return historyFolder;
    }

    public UndoneHistories getUndoneHistories() {
        return undoneHistories;
    }

    public Wrapper getWrapper() {
        return wrapper;
    }
}
