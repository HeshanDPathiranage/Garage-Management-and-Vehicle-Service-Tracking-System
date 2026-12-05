package lk.theekshana.garage.upload;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface UploadedImageRepository extends MongoRepository<UploadedImage, String> {}
