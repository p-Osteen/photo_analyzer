import 'dart:typed_data';

import 'package:photo_analyzer/src/photo_analyzer_method_channel.dart';

abstract class PhotoAnalyzerPlatform {
  static PhotoAnalyzerPlatform instance = MethodChannelPhotoAnalyzer();

  Future<List<Object?>> detectFaces({required Uint8List image});

  Future<String?> genderPrediction({required Uint8List image});


  Future<void> initilizeModel({required double threshold});
}
