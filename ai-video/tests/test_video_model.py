import sys
from pathlib import Path
import unittest
import torch
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from model import NewStarVideoUNet, TemporalAttention, VideoDiffusionSchedule

class VideoModelTests(unittest.TestCase):
    def test_denoiser_preserves_clip_shape(self):
        model=NewStarVideoUNet(base_channels=8)
        video=torch.randn(2,3,4,16,16)
        times=torch.tensor([1,5])
        output=model(video,times)
        self.assertEqual(output.shape,video.shape)
        tokens=torch.tensor([[0, 65, 66, 0],[0, 67, 0, 0]])
        conditioned=model(video,times,tokens)
        self.assertEqual(conditioned.shape,video.shape)
        self.assertTrue(torch.isfinite(conditioned).all())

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

    def test_sampler_is_seed_reproducible(self):
        model=NewStarVideoUNet(base_channels=8).eval()
        schedule=VideoDiffusionSchedule(2)
        shape=(1,3,2,8,8)
        a=schedule.sample(model,shape,torch.device('cpu'),seed=42)
        b=schedule.sample(model,shape,torch.device('cpu'),seed=42)
        self.assertTrue(torch.equal(a,b))

    def test_rejects_bad_video_shape(self):
        model=NewStarVideoUNet(base_channels=8)
        with self.assertRaises(ValueError):
            model(torch.randn(1,4,3,8,8),torch.tensor([1]))

if __name__=="__main__":
    unittest.main()
