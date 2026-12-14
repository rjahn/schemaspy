/*
 * Copyright (C) 2018 Nils Petzaell
 *
 * This file is part of SchemaSpy.
 *
 * SchemaSpy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SchemaSpy is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with SchemaSpy. If not, see <http://www.gnu.org/licenses/>.
 */
package org.schemaspy.output.diagram.vizjs;

import org.apache.commons.io.IOUtils;
import org.schemaspy.output.diagram.RenderException;
import org.schemaspy.output.diagram.Renderer;
import org.schemaspy.util.DefaultBufferedWriter;

import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;

import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;
import java.io.File;
import java.io.StringReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileOutputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

public class VizJSDot implements Renderer {

    private static final String ICON_SIZE = " , width: \"261px\" , height: \"261px\"";
    private static final int MB_64 = 1024 * 1024 * 64;
    protected ScriptEngine scriptEngine;
    
    private boolean createPng;

    public VizJSDot() {
    	this(true);
    }
    
    public VizJSDot(boolean createPng) {
    	this.createPng = createPng;

    	try {
            InputStream vizJs = VizJSDot.class.getResourceAsStream("/viz.js");
            if (vizJs == null) {
                throw new IllegalArgumentException("viz.js not found");
            }
            ScriptEngineManager scriptEngineManager = new ScriptEngineManager();
            scriptEngine = scriptEngineManager.getEngineByName("nashorn");
            scriptEngine.eval(IOUtils.toString(vizJs, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalArgumentException("viz.js", e);
        }
    }

    @Override
    public String identifier() {
        return "Viz.js 1.7.1 (Graphviz 2.40.1, Expat 2.1.0, Emscripten 1.37.9)";
    }

    @Override
    public String format() {
        return "svg";
    }

    public String render(File dotFile, File diagramFile) {
        try {
            String dotSource = IOUtils.toString(dotFile.toURI().toURL(), StandardCharsets.UTF_8);
            String svg = toSvg(dotSource, MB_64);
            try (Writer diagramWriter = new DefaultBufferedWriter(diagramFile)){
                IOUtils.write(svg, diagramWriter);
            }
            
            if (createPng) {
	            try {
	                if (diagramFile.getName().endsWith(".svg")) {
	                    PNGTranscoder transcoder = new PNGTranscoder();
	            
	                    try (OutputStream out = new FileOutputStream(diagramFile.getAbsolutePath().replace(".svg", ".png"))) {
			        String sanitizedSvg = svg.replace("stroke=\"transparent\"", "stroke=\"none\"")
	                                                 .replaceAll("stroke\\s*:\\s*transparent", "stroke:none");
	
	    		        TranscoderInput input = new TranscoderInput(new StringReader(sanitizedSvg));
	                        input.setURI(diagramFile.toURI().toString());
	
	                        TranscoderOutput output = new TranscoderOutput(out);
	                        transcoder.transcode(input, output);
	                    }
	                }
	            }
	            catch (Exception e) {
	                e.printStackTrace();
	            }
            }
            
            return "";
        } catch (Exception e) {
            throw new RenderException(e.getMessage());
        }
    }

    protected String toSvg(final String dotSource, int jsEngineMemorySize) {
        try {
            scriptEngine.getBindings(ScriptContext.ENGINE_SCOPE).put("dotSource", dotSource);
            return (String) scriptEngine.eval("Viz(dotSource,options = { totalMemory: "+jsEngineMemorySize
                    +" , images: [" +
                    "{ path: \"../../images/foreignKeys.png\"" + ICON_SIZE + " }," +
                    "{ path: \"../../images/primaryKeys.png\"" + ICON_SIZE + " }]})");
        } catch (ScriptException e) {
            throw new IllegalArgumentException(e);
        }
    }
}
