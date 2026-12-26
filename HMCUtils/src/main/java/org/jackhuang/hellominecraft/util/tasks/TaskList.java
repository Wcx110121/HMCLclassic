/*
 * Hello Minecraft!.
 * Copyright (C) 2013  huangyuhui <huanghongxun2008@126.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see {http://www.gnu.org/licenses/}.
 */
package org.jackhuang.hellominecraft.util.tasks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.jackhuang.hellominecraft.util.logging.HMCLog;

public class TaskList extends Thread {

    private final List<Task> taskQueue = new LinkedList<>();
    private final List<Runnable> allDone = new ArrayList<>();
    private final List<DoingDoneListener<Task>> taskListener = new ArrayList<>();
    private final AtomicInteger totalTasks = new AtomicInteger();
    private final Set<Task> running = Collections.newSetFromMap(new ConcurrentHashMap<Task, Boolean>());
    private final int maxWorkers = Math.max(4, Math.min(16, Runtime.getRuntime().availableProcessors() * 2));
    private int concurrency = Math.min(4, maxWorkers);
    private int successfulDownloads;
    private final ExecutorService workers = Executors.newFixedThreadPool(maxWorkers, runnable -> {
            Thread thread = new Thread(runnable, "HMCL download worker");
            thread.setDaemon(true);
            return thread;
        });
    private volatile boolean cancelled;
    private volatile boolean succeeded;

    public TaskList() {
        super("TaskList");
        setDaemon(true);
    }

    public void clean() {
        taskQueue.clear();
    }

    public void addAllDoneListener(Runnable listener) {
        allDone.add(listener);
    }

    public void addTaskListener(DoingDoneListener<Task> listener) {
        taskListener.add(listener);
    }

    public void addTask(Task task) {
        if (task != null)
            taskQueue.add(task);
    }

    public int taskCount() {
        return totalTasks.get();
    }

    public boolean succeeded() {
        return succeeded;
    }

    private boolean processTasks(Collection<Task> tasks, boolean onWorker) throws Exception {
        totalTasks.addAndGet(tasks.size());
        boolean success = true;
        if (onWorker || tasks.size() <= 1) {
            for (Task task : tasks) {
                if (cancelled)
                    return false;
                success &= executeTask(task, onWorker);
            }
        } else {
            java.util.concurrent.CompletionService<Task> results =
                new java.util.concurrent.ExecutorCompletionService<>(workers);
            java.util.Iterator<Task> pending = tasks.iterator();
            int active = 0;
            while (pending.hasNext() || active > 0) {
                if (cancelled)
                    return false;
                while (pending.hasNext() && active < concurrency) {
                    Task task = pending.next();
                    if (task == null)
                        continue;
                    task.setParallelExecuting(true);
                    results.submit(() -> executeTask(task, true) ? task : null);
                    active++;
                }
                if (active == 0)
                    break;
                active--;
                try {
                    Task completed = results.take().get();
                    success &= completed != null;
                    if (completed == null || (completed instanceof org.jackhuang.hellominecraft.util.tasks.download.FileDownloadTask
                        && ((org.jackhuang.hellominecraft.util.tasks.download.FileDownloadTask) completed).wasRetried())) {
                        concurrency = Math.max(2, concurrency / 2);
                        successfulDownloads = 0;
                    } else if (++successfulDownloads >= concurrency * 2) {
                        concurrency = Math.min(maxWorkers, concurrency + 1);
                        successfulDownloads = 0;
                    }
                } catch (ExecutionException e) {
                    HMCLog.err("Task worker failed", e.getCause());
                    success = false;
                }
            }
        }
        return success;
    }

    private boolean executeTask(Task task, boolean onWorker) {
        if (task == null)
            return true;
        if (cancelled)
            return false;
        running.add(task);
        try {
            Collection<Task> dependencies = orEmpty(task.getDependTasks());
            for (DoingDoneListener<Task> listener : task.getTaskListeners())
                listener.onDoing(task, dependencies);
            for (DoingDoneListener<Task> listener : taskListener)
                listener.onDoing(task, dependencies);
            task.areDependTasksSucceeded = processTasks(dependencies, onWorker);
            if (cancelled)
                return false;
            if (task.areDependTasksSucceeded)
                task.executeTask();
            Collection<Task> after = task.areDependTasksSucceeded && !task.isAborted()
                ? orEmpty(task.getAfterTasks()) : Collections.<Task>emptyList();
            for (DoingDoneListener<Task> listener : task.getTaskListeners())
                listener.onDone(task, after);
            for (DoingDoneListener<Task> listener : taskListener)
                listener.onDone(task, after);
            return task.areDependTasksSucceeded && !cancelled && !task.isAborted() && processTasks(after, onWorker);
        } catch (Throwable e) {
            if (!cancelled) {
                task.setFailReason(e);
                HMCLog.err("Task failed: " + task.getInfo(), e);
                for (DoingDoneListener<Task> listener : taskListener)
                    listener.onFailed(task);
                for (DoingDoneListener<Task> listener : task.getTaskListeners())
                    listener.onFailed(task);
            }
            return false;
        } finally {
            running.remove(task);
        }
    }

    private static Collection<Task> orEmpty(Collection<Task> tasks) {
        return tasks == null ? Collections.<Task>emptyList() : tasks;
    }

    @Override
    public void run() {
        try {
            totalTasks.set(taskQueue.size());
            boolean success = true;
            for (Task task : taskQueue) {
                if (cancelled)
                    return;
                success &= executeTask(task, false);
            }
            succeeded = success && !cancelled;
        } finally {
            workers.shutdownNow();
            if (!cancelled)
                for (Runnable listener : allDone)
                    listener.run();
        }
    }

    public boolean isEmpty() {
        return taskQueue.isEmpty();
    }

    public void abort() {
        cancelled = true;
        for (Task task : running)
            task.abort();
        workers.shutdownNow();
        interrupt();
    }
}
