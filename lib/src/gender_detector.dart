import 'dart:io';
import 'dart:typed_data';
import 'package:image/image.dart' as img;
import 'package:photo_analyzer/src/vgg_mean.dart';
import 'package:tflite_flutter/tflite_flutter.dart';

enum Gender { male, female }

class GenderResult {
  final Gender gender;
  GenderResult(this.gender);
}

class GenderDetector {
  /// Default input width for the model
  static const _kInputWidth = 128;

  /// Default input height for the model
  static const _kInputHeight = 128;

  /// Path to the TFLite model
  static const _kModelPath = 'packages/photo_analyzer/assets/gender.tflite';

  /// Interpreter for running the TFLite model
  late final Interpreter _interpreter;

  /// Private constructor for creating an instance of GenderDetector
  GenderDetector._create(this._interpreter);

  /// Closes the interpreter to release resources
  void close() {
    _interpreter.close();
  }

  /// Loads the Gender detector with default parameters
  static Future<GenderDetector> load() async {
    final interpreter = await Interpreter.fromAsset(_kModelPath);
    return GenderDetector._create(interpreter);
  }

  /// Detects Gender content from a file
  Future<GenderResult?> detectGenderFromFile(File imageFile) async {
    final image = img.decodeJpg(imageFile.readAsBytesSync());
    return image == null ? null : await detectGenderFromImage(image);
  }

  /// Detects Gender content from bytes
  Future<GenderResult?> detectGenderFromBytes(Uint8List imageData) async {
    final image = img.decodeImage(imageData);
    return image == null ? null : await detectGenderFromImage(image);
  }

  /// Detects Gender content from an image
  Future<GenderResult> detectGenderFromImage(img.Image image) async {
    img.Image resizedImage =
        img.copyResize(image, width: _kInputWidth, height: _kInputHeight);
    Uint8List input = _imageToByteList(resizedImage);
    final output = List.filled(1 * 2, 0.0).reshape([1, 2]);
    _interpreter.run(input, output);
    List<double> result = output.first ?? [];
    return GenderResult(
      result[0] > result[1] ? Gender.male : Gender.female,
    );
  }

  /// Converts an image to a byte list suitable for the model input
  Uint8List _imageToByteList(img.Image image) {
    final buffer = Uint8List(_kInputWidth * _kInputHeight * 3 * 4);
    final byteBuffer = buffer.buffer;
    final imgData = Float32List.view(byteBuffer);

    int index = 0;
    for (var i = 0; i < _kInputHeight; i++) {
      for (var j = 0; j < _kInputWidth; j++) {
        var pixel = image.getPixel(j, i);
        imgData[index++] = (pixel.b - VggMean.blue).toDouble();
        imgData[index++] = (pixel.g - VggMean.green).toDouble();
        imgData[index++] = (pixel.r - VggMean.red).toDouble();
      }
    }
    return buffer;
  }
}
