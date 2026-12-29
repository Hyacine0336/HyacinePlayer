// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import java.io.IOException

class CloudApiException(val status: Int, message: String) : IOException(message)
