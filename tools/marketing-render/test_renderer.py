import json
import tempfile
import unittest
from pathlib import Path

from renderer import config, process, worker_lock

class QueueTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.root=Path(self.tmp.name)
        self.key="demo-0001"
        self.job=self.root/"entrada"/self.key
        self.job.mkdir(parents=True)
        self.data={"demo_ficticia":True,"clip":"fluxo.mp4","gancho":"Sem retrabalho?",
                   "cta":"Solicite acesso","roteiro":"Uma demonstração com dados fictícios."}
        (self.job/"fluxo.mp4").write_bytes(b"fixture")
        self.save()

    def tearDown(self): self.tmp.cleanup()

    def save(self):
        (self.job/"job.json").write_text(json.dumps(self.data))

    def mock_render(self, job, dest, _models):
        (dest/"resultado.json").write_text('{"publicado":false}')

    def test_saida_atomica_sem_duplicacao(self):
        self.assertEqual(process(self.root,self.root,48,self.mock_render),"PRONTO_PARA_REVISAO")
        self.assertEqual(process(self.root,self.root,48,self.mock_render),"SEM_PECAS_NA_FILA")
        self.assertTrue((self.root/"prontos"/self.key/"resultado.json").exists())

    def test_limite_local_distinto_da_publicacao(self):
        self.assertEqual(process(self.root,self.root,1,self.mock_render),"PRONTO_PARA_REVISAO")
        self.assertEqual(process(self.root,self.root,1,self.mock_render),"LIMITE_LOCAL_DE_PRODUCAO")

    def test_lock(self):
        with worker_lock(self.root):
            self.assertEqual(process(self.root,self.root,48,self.mock_render),"OUTRO_RENDER_EM_ANDAMENTO")

    def test_bloqueia_dados_nao_verificados(self):
        self.data["demo_ficticia"]=False; self.save()
        with self.assertRaises(ValueError):
            process(self.root,self.root,48,self.mock_render)
        self.assertTrue((self.root/"falhas"/(self.key+".json")).exists())
        self.assertEqual(process(self.root,self.root,48,self.mock_render),"SEM_PECAS_NA_FILA")

    def test_bloqueia_traversal_e_symlink(self):
        self.data["clip"]="../fluxo.mp4"; self.save()
        with self.assertRaises(ValueError):
            config(self.root/"entrada",self.key)
        self.data["clip"]="link.mp4";self.save()
        (self.job/"link.mp4").symlink_to(self.job/"fluxo.mp4")
        with self.assertRaises(ValueError):
            config(self.root/"entrada",self.key)

if __name__=="__main__": unittest.main()
