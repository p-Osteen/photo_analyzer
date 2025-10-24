import 'dart:typed_data';
import 'src/photo_analyzer_platform_interface.dart';

class PhotoAnalyzer {
  static PhotoAnalyzer instance = PhotoAnalyzer._();

  factory PhotoAnalyzer() {
    return instance;
  }
  PhotoAnalyzer._();

  Future<List<Object?>> detectFaces({required Uint8List image}) {
    return PhotoAnalyzerPlatform.instance.detectFaces(image: image);
  }

  Future<String?> genderPrediction({required Uint8List image}) {
    return PhotoAnalyzerPlatform.instance.genderPrediction(image: image);
  }

  Future<void> initilizeModel({required double threshold}) {
    return PhotoAnalyzerPlatform.instance.initilizeModel(threshold: threshold);
  }
}
