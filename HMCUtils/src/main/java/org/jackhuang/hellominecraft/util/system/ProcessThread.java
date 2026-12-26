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
package org.jackhuang.hellominecraft.util.system;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import org.jackhuang.hellominecraft.util.logging.HMCLog;
import org.jackhuang.hellominecraft.util.EventHandler;

/**
 *
 * @author huangyuhui
 */
public class ProcessThread extends Thread {

    JavaProcess p;

    public final EventHandler<String> printlnEvent = new EventHandler<>(this);
    public final EventHandler<JavaProcess> stopEvent = new EventHandler<>(this);

    public ProcessThread(JavaProcess process) {
        p = process;
    }

    public JavaProcess getProcess() {
        return p;
    }

    @Override
    public void run() {
        setName("ProcessMonitor");
        InputStreamReader br = null;
        try {
            InputStream in = p.getRawProcess().getInputStream();
            try {
                br = new InputStreamReader(in, System.getProperty("sun.jnu.encoding", "UTF-8"));
            } catch (UnsupportedEncodingException ex) {
                HMCLog.warn("Unsupported encoding: " + System.getProperty("sun.jnu.encoding", "UTF-8"), ex);
                br = new InputStreamReader(in);
            }

            java.io.BufferedReader reader = new java.io.BufferedReader(br);
            String line;
            while ((line = reader.readLine()) != null) {
                printlnEvent.execute(line);
                System.out.println("Minecraft: " + line);
                p.recordLine(line);
            }
            p.getRawProcess().waitFor();
            stopEvent.execute(p);
        } catch (Exception e) {
            HMCLog.err("An error occured when reading process stdout/stderr.", e);
        } finally {
            IOUtils.closeQuietly(br);
            p.unregister();
        }
    }
}
