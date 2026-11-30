import sys
from pathlib import Path
import unittest
import torch
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from model import NewStarVideoUNet, TemporalAttention, VideoDiffusionSchedule


class VideoModelTests(unittest.TestCase):
    def test_denoiser_preserves_clip_shape_and_accepts_reference_image(self):
        model=NewStarVideoUNet(base_channels=8)
        video=torch.randn(2,3,4,16,16)
        times=torch.tensor([1,5])
        output=model(video,times)
        self.assertEqual(output.shape,video.shape)
        tokens=torch.tensor([[0, 65, 66, 0],[0, 67, 0, 0]])
        conditioned=model(video,times,tokens)
        self.assertEqual(conditioned.shape,video.shape)
        reference=torch.randn(2,3,12,10,requires_grad=True)
        image_conditioned=model(video,times,tokens,reference)
        self.assertEqual(image_conditioned.shape,video.shape)
        image_conditioned.square().mean().backward()
        self.assertIsNotNone(reference.grad)
        self.assertTrue(torch.isfinite(reference.grad).all())
        empty_prompt = model(video, times, torch.zeros(2, 128, dtype=torch.long))
        self.assertTrue(torch.isfinite(empty_prompt).all())
        with self.assertRaises(ValueError):
            model(video, times, torch.zeros(2, 129, dtype=torch.long))

    def test_reference_image_rejects_wrong_batch(self):
        model=NewStarVideoUNet(base_channels=8)
        with self.assertRaises(ValueError):
            model(torch.randn(2,3,2,8,8),torch.tensor([1,2]),reference_image=torch.randn(1,3,8,8))

    def test_temporal_attention_preserves_shape_and_backpropagates(self):
        attention=TemporalAttention(channels=16,heads=4)
        video=torch.randn(2,16,3,4,4,requires_grad=True)
        output=attention(video)
        self.assertEqual(output.shape,video.shape)
        output.square().mean().backward()
        self.assertIsNotNone(video.grad)
        self.assertTrue(torch.isfinite(video.grad).all())

    def test_schedule_add_noise_preserves_shape(self):
        schedule=VideoDiffusionSchedule(10)
        clean=torch.randn(2,3,4,8,8)
        noisy=schedule.add_noise(clean,torch.randn_like(clean),torch.tensor([0,9]))
        self.assertEqual(noisy.shape,clean.shape)
        self.assertTrue(torch.isfinite(noisy).all())

    def test_sampler_is_seed_reproducible_with_reference(self):
        model=NewStarVideoUNet(base_channels=8).eval()
        schedule=VideoDiffusionSchedule(2)
        shape=(1,3,2,8,8)
        reference=torch.randn(1,3,9,11)
        a=schedule.sample(model,shape,torch.device("cpu"),seed=42,reference_image=reference)
        b=schedule.sample(model,shape,torch.device("cpu"),seed=42,reference_image=reference)
        self.assertTrue(torch.equal(a,b))

    def test_rejects_bad_video_shape(self):
        model=NewStarVideoUNet(base_channels=8)
        with self.assertRaises(ValueError):
            model(torch.randn(1,4,3,8,8),torch.tensor([1]))


if __name__=="__main__":
    unittest.main()
