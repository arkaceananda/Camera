package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.MotionPhotoFormat
import com.arka.camera.engine.format.MotionPhotoMetadata

/** Writes the APP1 XMP segment that indexes the appended MP4. */
object MotionPhotoXmpWriter {

    fun write(metadata: MotionPhotoMetadata, videoLengthBytes: Int): ByteArray {
        require(videoLengthBytes >= 0) { "videoLengthBytes must be non-negative: $videoLengthBytes" }

        val payload = MotionPhotoFormat.XMP_HEADER.toByteArray(Charsets.US_ASCII) +
            buildXmp(metadata, videoLengthBytes).toByteArray(Charsets.UTF_8)

        require(payload.size <= MotionPhotoFormat.MAX_APP1_PAYLOAD) {
            "XMP payload too large for one APP1 segment: ${payload.size}"
        }

        val segmentLength = payload.size + 2
        return byteArrayOf(
            0xFF.toByte(),
            0xE1.toByte(),
            (segmentLength shr 8).toByte(),
            segmentLength.toByte(),
        ) + payload
    }

    private fun buildXmp(metadata: MotionPhotoMetadata, videoLengthBytes: Int): String = """
        |<x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Adobe XMP Core 5.1.0-jc003">
        |  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
        |    <rdf:Description rdf:about=""
        |        xmlns:GCamera="${MotionPhotoFormat.GCAMERA_NS}"
        |        xmlns:Container="${MotionPhotoFormat.CONTAINER_NS}"
        |        xmlns:Item="${MotionPhotoFormat.ITEM_NS}"
        |        GCamera:MotionPhoto="1"
        |        GCamera:MotionPhotoVersion="${MotionPhotoFormat.VERSION}"
        |        GCamera:MotionPhotoPresentationTimestampUs="${metadata.stillTimestampUs}">
        |      <Container:Directory>
        |        <rdf:Seq>
        |          <rdf:li rdf:parseType="Resource">
        |            <Container:Item Item:Mime="${MotionPhotoFormat.mimeForStill(metadata.stillFormat)}" Item:Semantic="${MotionPhotoFormat.SEMANTIC_PRIMARY}" Item:Length="0" Item:Padding="0"/>
        |          </rdf:li>
        |          <rdf:li rdf:parseType="Resource">
        |            <Container:Item Item:Mime="${MotionPhotoFormat.MIME_MP4}" Item:Semantic="${MotionPhotoFormat.SEMANTIC_MOTION_PHOTO}" Item:Length="$videoLengthBytes" Item:Padding="0"/>
        |          </rdf:li>
        |        </rdf:Seq>
        |      </Container:Directory>
        |    </rdf:Description>
        |  </rdf:RDF>
        |</x:xmpmeta>
    """.trimMargin()
}
