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
package org.schemaspy.output.diagram.viz3js;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.apache.commons.io.IOUtils;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.schemaspy.output.diagram.RenderException;
import org.schemaspy.output.diagram.Renderer;
import org.schemaspy.util.DefaultBufferedWriter;

public class Viz3JSDot implements Renderer {

	private static final String VIZ_INSTANCE_VAR = "__vizInstance";
	
	private static Context context;
    
    private static ReentrantLock renderLock = new ReentrantLock();
    private static volatile boolean closed = false;
    
    private boolean createPng;
    
    public record ImageSpec(String name, Object width, Object height) {
        public ImageSpec {
            Objects.requireNonNull(name, "name can't be null");
            Objects.requireNonNull(width, "width can't be null");
            Objects.requireNonNull(height, "height can't be null");
        }
    }    

    public Viz3JSDot() {
    	this(true);
    }
    
    public Viz3JSDot(boolean createPng) {
    	this.createPng = createPng;
    	
    	if (context == null) {
	    	try {
	            InputStream jsStream = Viz3JSDot.class.getResourceAsStream("/viz3.js");
	            if (jsStream == null) {
	                throw new IllegalStateException("JS-Ressource nicht gefunden: /viz3.js");
	            }
	
	            Source vizBundle = Source.newBuilder(
	                    "js",
	                    new InputStreamReader(jsStream, StandardCharsets.UTF_8),
	                    "/viz3.js"
	            ).build();
	
				//boolean hasWasm = Engine.newBuilder().build().getLanguages().containsKey("wasm");
				//System.out.println("WASM available: " + hasWasm);	            
	            
	            context = Context.newBuilder("js", "wasm")
	                    .allowHostAccess(HostAccess.ALL)
	                    .allowPolyglotAccess(PolyglotAccess.ALL)
	                    .option("js.ecmascript-version", "2023")
	                    .option("js.webassembly", "true")
	                    .option("engine.WarnInterpreterOnly", "false")
	                    .build();
	            
				Value bindings = context.getBindings("js");
				bindings.putMember("__StandardCharsets", StandardCharsets.class);
				bindings.putMember("__StringClass", String.class);
				bindings.putMember("__byteArrayClass", byte[].class);	
				bindings.putMember("__secureRandom", new java.security.SecureRandom());
	            
				context.eval("js", """
			        if (typeof globalThis.TextDecoder === "undefined") {
			            globalThis.TextDecoder = class TextDecoder {
			                constructor(label = "utf-8") {
			                    this.encoding = String(label || "utf-8").toLowerCase();
			                }
			                decode(input) {
			                    if (!input) {
			                        return "";
			                    }
			                    const view = ArrayBuffer.isView(input)
			                        ? new Uint8Array(input.buffer, input.byteOffset, input.byteLength)
			                        : new Uint8Array(input);
			                    const charsets = globalThis.__StandardCharsets;
			                    const utf8 = charsets && charsets.UTF_8 ? charsets.UTF_8 : null;
			                    const latin1 = charsets && charsets.ISO_8859_1 ? charsets.ISO_8859_1 : null;
			                    const charset = (this.encoding === "utf-8" || this.encoding === "utf8")
			                        ? utf8
			                        : (latin1 || utf8);
			
			                    if (!charset || typeof globalThis.__StringClass === "undefined" || typeof globalThis.__byteArrayClass === "undefined") {
			                        let out = "";
			                        for (let i = 0; i < view.length; i++) {
			                            out += String.fromCharCode(view[i] & 0xff);
			                        }
			                        return out;
			                    }
			
			                    const bytes = new __byteArrayClass(view.length);
			                    for (let i = 0; i < view.length; i++) {
			                        bytes[i] = view[i] & 0xff;
			                    }
			                    return String(new __StringClass(bytes, charset));
			                }
			            };
			        }
			
			        if (typeof globalThis.TextEncoder === "undefined") {
			            globalThis.TextEncoder = class TextEncoder {
			                constructor() {
			                    this.encoding = "utf-8";
			                }
			                encode(str = "") {
			                    const text = String(str);
			                    if (typeof globalThis.__StandardCharsets !== "undefined" && globalThis.__StandardCharsets.UTF_8) {
			                        const bytes = text.getBytes(globalThis.__StandardCharsets.UTF_8);
			                        const out = new Uint8Array(bytes.length);
			                        for (let i = 0; i < bytes.length; i++) {
			                            out[i] = bytes[i] & 0xff;
			                        }
			                        return out;
			                    }
			                    const utf8Str = unescape(encodeURIComponent(text));
			                    const out = new Uint8Array(utf8Str.length);
			                    for (let i = 0; i < utf8Str.length; i++) {
			                        out[i] = utf8Str.charCodeAt(i) & 0xff;
			                    }
			                    return out;
			                }
			            };
			        }
			
			        if (typeof globalThis.crypto === "undefined") {
			            globalThis.crypto = {
			                getRandomValues(typedArray) {
			                    if (!typedArray || typeof typedArray.length !== "number") {
			                        throw new TypeError("Expected TypedArray");
			                    }
			                    const len = typedArray.length;
			                    const bytesPerElem = typedArray.BYTES_PER_ELEMENT || 1;
			                    const totalBytes = len * bytesPerElem;
			                    const raw = new __byteArrayClass(totalBytes);
			                    __secureRandom.nextBytes(raw);
			
			                    const view = new DataView(
			                        typedArray.buffer,
			                        typedArray.byteOffset,
			                        totalBytes
			                    );
			                    const littleEndian = true;
			                    for (let i = 0; i < len; i++) {
			                        const offset = i * bytesPerElem;
			                        if (bytesPerElem === 1) {
			                            view.setUint8(offset, raw[i] & 0xff);
			                        } else if (bytesPerElem === 2) {
			                            const val = ((raw[offset] & 0xff) << 8) | (raw[offset + 1] & 0xff);
			                            view.setUint16(offset, val, littleEndian);
			                        } else if (bytesPerElem === 4) {
			                            const val =
			                                ((raw[offset] & 0xff) << 24) |
			                                ((raw[offset + 1] & 0xff) << 16) |
			                                ((raw[offset + 2] & 0xff) << 8) |
			                                (raw[offset + 3] & 0xff);
			                            view.setUint32(offset, val >>> 0, littleEndian);
			                        } else if (bytesPerElem === 8 && typeof view.setBigUint64 === "function") {
			                            let big = 0n;
			                            for (let b = 0; b < 8; b++) {
			                                big = (big << 8n) | BigInt(raw[offset + b] & 0xff);
			                            }
			                            view.setBigUint64(offset, big, littleEndian);
			                        } else {
			                            for (let b = 0; b < bytesPerElem; b++) {
			                                view.setUint8(offset + b, raw[offset + b] & 0xff);
			                            }
			                        }
			                    }
			                    return typedArray;
			                }
			            };
			        }
			        """);
	
	            context.eval(vizBundle);
	
	            CompletableFuture<Value> readyFuture = new CompletableFuture<>();
	            bindings.putMember("__onVizReady", (Runnable) () -> readyFuture.complete(null));
	            bindings.putMember("__onVizError", (Consumer<Object>) err ->
	                    readyFuture.completeExceptionally(
	                            new IllegalStateException("Viz.instance() fehlgeschlagen: " + err)
	                    ));
	
				context.eval("js", """
			        Promise.resolve()
			           .then(() => Viz.instance())
			           .then(instance => {
			               globalThis.__vizInstance = instance;
			               __onVizReady();
			           })
			           .catch(err => __onVizError(err));
			        """);
	
	            readyFuture.get();
	        } catch (Exception e) {
	            close();
	            throw new IllegalStateException("Initialisierung von GraalVizRenderer fehlgeschlagen", e);
	        }    
    	}
    }

    @Override
    public String identifier() {
        return "Viz.js 3.32.0 (Graphviz 16.1.3, Expat 2.11.0, Emsdk 7.0.4)";
    }

    @Override
    public String format() {
        return "svg";
    }
    
    private void close() {
        try {
            if (!closed) {
            	closed = true;
            	
            	if (context != null) {
            		context.close();
            	}
            }
        } 
        catch (Exception ignored) {
        }
    }    

    public String render(File dotFile, File diagramFile) {
        try {
            String dotSource = IOUtils.toString(dotFile.toURI().toURL(), StandardCharsets.UTF_8);
            String svg = toSvg(dotSource);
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

    protected String toSvg(final String dotSource) {
    	Objects.requireNonNull(dotSource, "dotSource darf nicht null sein");
    	
        if (closed) {
            throw new IllegalStateException("Renderer already closed");
        }

        renderLock.lock();
        try {
        	
            if (closed) {
            	throw new IllegalStateException("Renderer already closed");
            }

            List<ImageSpec> images = List.of(
        		new ImageSpec("../../images/foreignKeys.png", 11, 12),
        		new ImageSpec("../../images/primaryKeys.png", 11, 12)
    		);
            
            CompletableFuture<String> resultFuture = new CompletableFuture<>();
            Value bindings = context.getBindings("js");
            bindings.putMember("__dotInput", dotSource);
            bindings.putMember("__imagesSpec", images);
            bindings.putMember("__onRenderSuccess", (Consumer<String>) resultFuture::complete);
            bindings.putMember("__onRenderError", (Consumer<Object>) err ->
                    resultFuture.completeExceptionally(
                            new RuntimeException("DOT-Rendering fehlgeschlagen: " + formatJsError(err))
                    ));
            
            context.eval("js", """
                    Promise.resolve()
                       .then(() => {
                           const mappedImages = Array.from(__imagesSpec || []).map(img => ({
                               name: String(img.name()),
                               width: img.width(),
                               height: img.height()
                           }));
                           const options = {
                               format: "svg",
                               engine: "dot",
                               images: mappedImages
                           };
                           return %s.renderString(__dotInput, options);
                       })
                       .then(svg => {
                           if (typeof svg !== "string") {
                               throw new Error("Erwarteter SVG-String, erhalten: " + typeof svg);
                           }
                           __onRenderSuccess(svg);
                       })
                       .catch(err => __onRenderError(err));
                    """.formatted(VIZ_INSTANCE_VAR));

            return resultFuture.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("DOT-Rendering canceled", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            
            throw new RuntimeException(cause.getMessage(), cause);
        } catch (Exception e) {
            throw new RuntimeException("Unexpected exception", e);
        } finally {
            renderLock.unlock();
        }   	
    }
    
    private static String formatJsError(Object err) {
        if (err == null) {
            return "unknown error";
        }
        
        if (err instanceof Value value) {
            if (value.hasMember("stack")) {
                return value.getMember("stack").toString();
            }
            return value.toString();
        }
        
        return String.valueOf(err);
    }    
}
