package com.chethan616.clearpdf

import androidx.core.content.FileProvider

/**
 * Dedicated FileProvider subclass so :artefact's provider (`${applicationId}.files`)
 * does not collide with :app's `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`)
 * during Android manifest merging.
 */
class ArtefactFileProvider : FileProvider()
