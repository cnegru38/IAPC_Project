package com.example.ingestdynamic.rag.config.service;

import com.example.ingestdynamic.rag.config.data.FetchProperties;
import com.example.ingestdynamic.rag.config.data.FetchedContent;
import com.example.ingestdynamic.rag.config.exception.FetchException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class UrlFetcher {

    private final FetchProperties props;
    private final boolean blockInternalAddresses;
    private final HttpClient client;

    @Autowired
    public UrlFetcher(FetchProperties props) {
        this(props, true);
    }

    /** The second argument is only switched off in tests, which talk to a server on localhost. */
    public UrlFetcher(FetchProperties props, boolean blockInternalAddresses) {
        this.props = props;
        this.blockInternalAddresses = blockInternalAddresses;
        this.client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)   // redirects are followed by hand, and checked
                .connectTimeout(Duration.ofSeconds(props.timeoutSeconds()))
                .build();
    }

    public FetchedContent fetch(String url) {
        URI uri = parse(url);
        for (int hop = 0; hop <= props.maxRedirects(); hop++) {
            checkAllowed(uri);
            HttpResponse<InputStream> response = send(uri);
            try (InputStream body = response.body()) {
                int status = response.statusCode();
                if (status >= 300 && status < 400) {
                    String location = response.headers().firstValue("Location").orElseThrow(
                            () -> new FetchException(HttpStatus.BAD_GATEWAY, "Redirect without a Location header"));
                    uri = uri.resolve(location);
                    continue;
                }
                if (status != 200) {
                    throw new FetchException(HttpStatus.BAD_GATEWAY, "Remote server answered " + status);
                }
                byte[] bytes = body.readNBytes(props.maxBytes() + 1);
                if (bytes.length > props.maxBytes()) {
                    throw new FetchException(HttpStatus.PAYLOAD_TOO_LARGE,
                            "Remote content is larger than " + props.maxBytes() + " bytes");
                }
                String contentType = response.headers().firstValue("Content-Type").orElse("");
                return new FetchedContent(uri.toString(), contentType, bytes);
            } catch (IOException e) {
                throw new FetchException(HttpStatus.BAD_GATEWAY, "Could not read the remote content");
            }
        }
        throw new FetchException(HttpStatus.BAD_GATEWAY, "Too many redirects");
    }

    private URI parse(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException | NullPointerException e) {
            throw new FetchException(HttpStatus.BAD_REQUEST, "Not a valid URL");
        }
    }

    private void checkAllowed(URI uri) {
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new FetchException(HttpStatus.BAD_REQUEST, "Only http and https URLs are allowed");
        }
        if (uri.getHost() == null || uri.getUserInfo() != null) {
            throw new FetchException(HttpStatus.BAD_REQUEST, "URL must have a host and no credentials");
        }
        if (!blockInternalAddresses) {
            return;
        }
        try {
            for (InetAddress a : InetAddress.getAllByName(uri.getHost())) {
                if (isInternal(a)) {
                    throw new FetchException(HttpStatus.BAD_REQUEST, "Internal addresses are not allowed");
                }
            }
        } catch (UnknownHostException e) {
            throw new FetchException(HttpStatus.BAD_GATEWAY, "Unknown host: " + uri.getHost());
        }
    }

    private boolean isInternal(InetAddress a) {
        byte[] b = a.getAddress();
        boolean uniqueLocalV6 = b.length == 16 && (b[0] & 0xFE) == 0xFC;   // fc00::/7
        return a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress() || uniqueLocalV6;
    }

    private HttpResponse<InputStream> send(URI uri) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(props.timeoutSeconds()))
                .header("User-Agent", "EduPulse-Ingest/1.0")
                .header("Accept", "text/html,application/pdf,text/plain,text/markdown;q=0.9")
                .GET()
                .build();
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FetchException(HttpStatus.BAD_GATEWAY, "Interrupted while fetching");
        } catch (IOException e) {
            throw new FetchException(HttpStatus.BAD_GATEWAY, "Could not reach " + uri.getHost());
        }
    }
}
