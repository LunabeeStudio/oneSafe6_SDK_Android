/*
 * Copyright (c) 2026 Lunabee Studio
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package studio.lunabee.onesafe

/**
 * Strip diacritics (combining marks) from a string. Used for alphabetic indexing
 * so equivalent characters like "é" and "e" sort together.
 *
 * Implemented via java.text.Normalizer on JVM and NSString.decomposedStringWithCanonicalMapping
 * on iOS. Both yield NFD (canonical decomposition); the combining-mark cleanup is identical.
 */
expect fun String.removeDiacritics(): String

/**
 * Remove diacritics and lowercase the string using the platform's default locale.
 * Used to normalize text before indexing or matching against a user query.
 */
expect fun String.transformForSearch(): String
