/*
 * ====================================================================
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 * ====================================================================
 *
 * This software consists of voluntary contributions made by many
 * individuals on behalf of the Apache Software Foundation.  For more
 * information on the Apache Software Foundation, please see
 * <http://www.apache.org/>.
 *
 */
package org.apache.hc.client5.http.impl.auth;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.apache.hc.client5.http.auth.AuthenticationException;
import org.apache.hc.core5.annotation.Internal;

/**
 * @since 5.2
 */
@Internal
public class AuthSchemeSupport {

    /**
     * Returns the {@link Charset} the {@code charset} authentication parameter asks for.
     * <p>
     * The protocol specification defines {@code UTF-8}, matched case-insensitively, as the
     * only valid value of that parameter. Any other value is rejected rather than letting
     * the challenge choose how the credentials get encoded.
     *
     * @throws AuthenticationException if {@code charsetName} is neither {@code null} nor
     *   {@code UTF-8}.
     */
    public static Charset parseCharset(
            final String charsetName, final Charset defaultCharset) throws AuthenticationException {
        if (charsetName == null) {
            return defaultCharset;
        }
        if (!StandardCharsets.UTF_8.name().equalsIgnoreCase(charsetName)) {
            throw new AuthenticationException("Unsupported charset: " + charsetName);
        }
        return StandardCharsets.UTF_8;
    }

}
